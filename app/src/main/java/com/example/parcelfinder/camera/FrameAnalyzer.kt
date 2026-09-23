package com.example.parcelfinder.camera

import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.OutputTransform
import androidx.camera.view.TransformExperimental
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class FrameMetadata(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val sequence: Long,
)

@OptIn(markerClass = [TransformExperimental::class])
data class OcrFrameResult(
    val ocrResult: OcrResult,
    val sourceTransform: OutputTransform,
)

@OptIn(markerClass = [TransformExperimental::class])
class FrameAnalyzer(
    private val ocrEngine: OcrEngine,
    private val resultExecutor: Executor,
    private val onFrameObserved: (FrameMetadata) -> Unit,
    private val onOcrResult: (OcrFrameResult) -> Unit,
    private val onOcrError: (Throwable) -> Unit,
) : ImageAnalysis.Analyzer {
    private val frameSequence = AtomicLong(0)
    private val isOcrProcessing = AtomicBoolean(false)
    private var lastFrameReportTimeMillis = 0L
    private var lastOcrStartedTimeMillis = 0L
    private var lastOcrLogTimeMillis = 0L
    private val imageProxyTransformFactory = ImageProxyTransformFactory().apply {
        // ML Kit 处理完整 MediaImage，返回框不是以 ImageProxy cropRect 左上角为原点。
        // false 让 source transform 与 ML Kit 的完整图像坐标原点保持一致。
        isUsingCropRect = false
        // ML Kit 接收 rotationDegrees 后返回已旋转图像坐标，source transform 必须包含相同旋转。
        isUsingRotationDegrees = true
    }
    @ExperimentalGetImage
    override fun analyze(image: ImageProxy) {
        val sequence = frameSequence.incrementAndGet()
        val nowMillis = SystemClock.elapsedRealtime()
        reportFrameMetadataIfNeeded(image, sequence, nowMillis)

        if (nowMillis - lastOcrStartedTimeMillis < OCR_INTERVAL_MILLIS ||
            !isOcrProcessing.compareAndSet(false, true)
        ) {
            image.close()
            return
        }

        val mediaImage = image.image
        if (mediaImage == null) {
            isOcrProcessing.set(false)
            image.close()
            return
        }

        lastOcrStartedTimeMillis = nowMillis
        try {
            val sourceTransform = imageProxyTransformFactory.getOutputTransform(image)
            val rotationDegrees = image.imageInfo.rotationDegrees
            ocrEngine.process(
                OcrInput.CameraFrame(
                    image = mediaImage,
                    rotationDegrees = rotationDegrees,
                ),
            ) { result ->
                try {
                    resultExecutor.execute {
                        result.fold(
                            onSuccess = { ocrResult ->
                                logOcrResultIfNeeded(ocrResult)
                                onOcrResult(
                                    OcrFrameResult(
                                        ocrResult = ocrResult,
                                        sourceTransform = sourceTransform,
                                    ),
                                )
                            },
                            onFailure = { exception ->
                                Log.e(TAG, "实时 OCR 处理失败", exception)
                                onOcrError(exception)
                            },
                        )
                    }
                } finally {
                    // ML Kit 异步读取 MediaImage，必须等任务完成后再释放对应 ImageProxy。
                    image.close()
                    isOcrProcessing.set(false)
                }
            }
        } catch (exception: Exception) {
            Log.e(TAG, "提交 Camera Frame 到 OCR 引擎失败", exception)
            resultExecutor.execute { onOcrError(exception) }
            image.close()
            isOcrProcessing.set(false)
        }
    }

    private fun reportFrameMetadataIfNeeded(
        image: ImageProxy,
        sequence: Long,
        now: Long,
    ) {
        if (sequence != 1L && now - lastFrameReportTimeMillis < REPORT_INTERVAL_MILLIS) return

        lastFrameReportTimeMillis = now
        val metadata = FrameMetadata(
            width = image.width,
            height = image.height,
            rotationDegrees = image.imageInfo.rotationDegrees,
            sequence = sequence,
        )
        Log.d(
            TAG,
            "收到 Camera Frame：${metadata.width}x${metadata.height}, " +
                "rotationDegrees=${metadata.rotationDegrees}, cropRect=${image.cropRect}, " +
                "sequence=$sequence",
        )
        resultExecutor.execute { onFrameObserved(metadata) }
    }

    private fun logOcrResultIfNeeded(result: OcrResult) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastOcrLogTimeMillis < REPORT_INTERVAL_MILLIS) return

        lastOcrLogTimeMillis = now
        Log.d(
            TAG,
            "OCR 完成：processingTimeMs=${result.processingTimeMs}, " +
                "textLength=${result.text.length}",
        )
    }

    private companion object {
        const val TAG = "ParcelFrameAnalyzer"
        const val REPORT_INTERVAL_MILLIS = 1_000L
        const val OCR_INTERVAL_MILLIS = 300L
    }
}
