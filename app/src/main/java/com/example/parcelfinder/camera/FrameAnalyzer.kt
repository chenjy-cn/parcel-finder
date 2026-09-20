package com.example.parcelfinder.camera

import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

data class FrameMetadata(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val sequence: Long,
)

class FrameAnalyzer(
    private val resultExecutor: Executor,
    private val onFrameObserved: (FrameMetadata) -> Unit,
) : ImageAnalysis.Analyzer {
    private val frameSequence = AtomicLong(0)
    private var lastReportTimeMillis = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val sequence = frameSequence.incrementAndGet()
            val now = SystemClock.elapsedRealtime()
            if (sequence == 1L || now - lastReportTimeMillis >= REPORT_INTERVAL_MILLIS) {
                lastReportTimeMillis = now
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
        } finally {
            // 无论分析成功还是异常都必须释放 ImageProxy，否则 Camera Pipeline 会停止产出新帧。
            image.close()
        }
    }

    private companion object {
        const val TAG = "ParcelFrameAnalyzer"
        const val REPORT_INTERVAL_MILLIS = 1_000L
    }
}
