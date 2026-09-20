package com.example.parcelfinder.camera

import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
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

class FrameAnalyzer(
    private val ocrEngine: OcrEngine,
    private val resultExecutor: Executor,
    private val onFrameObserved: (FrameMetadata) -> Unit,
    private val onOcrResult: (OcrResult) -> Unit,
    private val onOcrError: (Throwable) -> Unit,
) : ImageAnalysis.Analyzer {
    private val frameSequence = AtomicLong(0)
    private val isOcrProcessing = AtomicBoolean(false)
    private var lastFrameReportTimeMillis = 0L
    private var lastOcrStartedTimeMillis = 0L
    private var lastOcrLogTimeMillis = 0L

    @ExperimentalGetImage
    override fun analyze(image: ImageProxy) {
        val sequence = frameSequence.incrementAndGet()
        val now = SystemClock.elapsedRealtime()
        reportFrameMetadataIfNeeded(image, sequence, now)

        if (now - lastOcrStartedTimeMillis < OCR_INTERVAL_MILLIS ||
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

        lastOcrStartedTimeMillis = now
        try {
            ocrEngine.process(
                OcrInput.CameraFrame(
                    image = mediaImage,
                    rotationDegrees = image.imageInfo.rotationDegrees,
                ),
            ) { result ->
                try {
                    resultExecutor.execute {
                        result.fold(
                            onSuccess = { ocrResult ->
                                logOcrResultIfNeeded(ocrResult)
                                onOcrResult(ocrResult)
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
                "rotationDegrees=${metadata.rotationDegrees}, sequence=$sequence",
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
