package com.example.parcelfinder.camera

import android.graphics.Rect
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
import java.util.concurrent.atomic.AtomicLong

data class FrameMetadata(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val sequence: Long,
)

data class OcrFrameTiming(
    val sequence: Long,
    val cameraTimestampNanos: Long,
    val frameReceivedElapsedNanos: Long,
    val ocrStartedElapsedNanos: Long,
    val ocrFinishedElapsedNanos: Long,
)

/** Captured with the ImageProxy so an asynchronous OCR result cannot be diagnosed using a later frame. */
data class OcrFrameCoordinates(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val proxyCropRect: Rect,
    val mediaImageCropRect: Rect,
    val generation: Long,
)

data class FrameCounters(
    val received: Long,
    val started: Long,
    val succeeded: Long,
    val failed: Long,
    val skippedInterval: Long,
    val skippedBusy: Long,
    val missingImage: Long,
)

@OptIn(markerClass = [TransformExperimental::class])
data class OcrFrameResult(
    val ocrResult: OcrResult,
    val sourceTransform: OutputTransform,
    val timing: OcrFrameTiming,
    val coordinates: OcrFrameCoordinates,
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
    private val resultEpoch = ResolutionResultEpoch()
    private val ocrTaskGate = SingleOcrTaskGate()
    private val ocrStartedCount = AtomicLong(0)
    private val ocrSucceededCount = AtomicLong(0)
    private val ocrFailedCount = AtomicLong(0)
    private val skippedIntervalCount = AtomicLong(0)
    private val skippedBusyCount = AtomicLong(0)
    private val missingImageCount = AtomicLong(0)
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

    fun countersSnapshot(): FrameCounters = FrameCounters(
        received = frameSequence.get(),
        started = ocrStartedCount.get(),
        succeeded = ocrSucceededCount.get(),
        failed = ocrFailedCount.get(),
        skippedInterval = skippedIntervalCount.get(),
        skippedBusy = skippedBusyCount.get(),
        missingImage = missingImageCount.get(),
    )

    /** Rebind 后旧尺寸的异步 OCR 结果不可再发布到新的 Preview 坐标系。 */
    fun invalidatePendingResults() {
        resultEpoch.invalidate()
    }

    @ExperimentalGetImage
    override fun analyze(image: ImageProxy) {
        val sequence = frameSequence.incrementAndGet()
        val frameGeneration = resultEpoch.current()
        val frameReceivedElapsedNanos = SystemClock.elapsedRealtimeNanos()
        val nowMillis = frameReceivedElapsedNanos / NANOS_PER_MILLISECOND
        reportFrameMetadataIfNeeded(image, sequence, nowMillis)

        if (ocrTaskGate.isBusy()) {
            skippedBusyCount.incrementAndGet()
            image.close()
            return
        }
        if (nowMillis - lastOcrStartedTimeMillis < OcrRuntimeConfig.MIN_START_INTERVAL_MS) {
            skippedIntervalCount.incrementAndGet()
            image.close()
            return
        }
        if (!ocrTaskGate.tryBegin()) {
            skippedBusyCount.incrementAndGet()
            image.close()
            return
        }

        val mediaImage = image.image
        if (mediaImage == null) {
            missingImageCount.incrementAndGet()
            ocrTaskGate.end()
            image.close()
            return
        }

        lastOcrStartedTimeMillis = nowMillis
        ocrStartedCount.incrementAndGet()
        val cameraTimestampNanos = image.imageInfo.timestamp
        val ocrStartedElapsedNanos = SystemClock.elapsedRealtimeNanos()
        try {
            val sourceTransform = imageProxyTransformFactory.getOutputTransform(image)
            val rotationDegrees = image.imageInfo.rotationDegrees
            val coordinates = OcrFrameCoordinates(
                width = image.width,
                height = image.height,
                rotationDegrees = rotationDegrees,
                proxyCropRect = Rect(image.cropRect),
                mediaImageCropRect = Rect(mediaImage.cropRect),
                generation = frameGeneration,
            )
            ocrEngine.process(
                OcrInput.CameraFrame(
                    image = mediaImage,
                    rotationDegrees = rotationDegrees,
                ),
            ) { result ->
                val ocrFinishedElapsedNanos = SystemClock.elapsedRealtimeNanos()
                val timing = OcrFrameTiming(
                    sequence = sequence,
                    cameraTimestampNanos = cameraTimestampNanos,
                    frameReceivedElapsedNanos = frameReceivedElapsedNanos,
                    ocrStartedElapsedNanos = ocrStartedElapsedNanos,
                    ocrFinishedElapsedNanos = ocrFinishedElapsedNanos,
                )
                try {
                    resultExecutor.execute {
                        if (!resultEpoch.isCurrent(frameGeneration)) return@execute
                        result.fold(
                            onSuccess = { ocrResult ->
                                ocrSucceededCount.incrementAndGet()
                                logOcrResultIfNeeded(ocrResult)
                                onOcrResult(
                                    OcrFrameResult(
                                        ocrResult = ocrResult,
                                        sourceTransform = sourceTransform,
                                        timing = timing,
                                        coordinates = coordinates,
                                    ),
                                )
                            },
                            onFailure = { exception ->
                                ocrFailedCount.incrementAndGet()
                                Log.e(TAG, "实时 OCR 处理失败", exception)
                                onOcrError(exception)
                            },
                        )
                    }
                } finally {
                    // ML Kit 异步读取 MediaImage，必须等任务完成后再释放对应 ImageProxy。
                    image.close()
                    ocrTaskGate.end()
                }
            }
        } catch (exception: Exception) {
            ocrFailedCount.incrementAndGet()
            Log.e(TAG, "提交 Camera Frame 到 OCR 引擎失败", exception)
            resultExecutor.execute {
                if (resultEpoch.isCurrent(frameGeneration)) onOcrError(exception)
            }
            image.close()
            ocrTaskGate.end()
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
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
