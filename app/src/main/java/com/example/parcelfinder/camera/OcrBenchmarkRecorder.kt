package com.example.parcelfinder.camera

import android.os.SystemClock
import android.util.Log

/** 只有人工启动的 Segment 才产生 Benchmark 样本与日志。由 Camera 页主线程调用。 */
class OcrBenchmarkRecorder(
    private val intervalMs: Long = OcrRuntimeConfig.MIN_START_INTERVAL_MS,
) {
    private var activeSegment: BenchmarkSegment? = null
    private var lastReportNanos = 0L

    fun start(
        type: BenchmarkTestType,
        counters: FrameCounters,
        scenario: BenchmarkScenario = BenchmarkScenario.BASELINE,
        target: String = "",
        targetCount: Int = 0,
        runtime: BenchmarkRuntimeInfo = BenchmarkRuntimeInfo(),
        nowNanos: Long = SystemClock.elapsedRealtimeNanos(),
    ): BenchmarkSegmentSummary {
        check(activeSegment == null) { "Stop the active benchmark before starting another" }
        val segment = BenchmarkSegment(
            id = "$intervalMs-${scenario.name}-$nowNanos",
            intervalMs = intervalMs,
            type = type,
            startElapsedNanos = nowNanos,
            startingCounters = counters,
            scenario = scenario,
            target = target,
            targetCount = targetCount,
            runtimeAtStart = runtime,
        )
        activeSegment = segment
        lastReportNanos = nowNanos
        // 不把 target 或 OCR 原文写入 Logcat；真实包裹只留下 Scenario 与数字统计。
        Log.i(TAG, "SEGMENT_START id=${segment.id} type=$type scenario=$scenario intervalMs=$intervalMs " +
            "targetCount=$targetCount visibleLabels=${scenario.denseShelfSpec()?.visibleLabels ?: "unknown"} " +
            "resolution=${runtime.resolutionMode}:${runtime.tier?.plus(1) ?: "unknown"}:" +
            "${runtime.actualAnalysis?.let { "${it.width}x${it.height}" } ?: "unknown"} elapsedNs=$nowNanos")
        return segment.summary(counters, nowNanos)
    }

    fun stop(
        counters: FrameCounters,
        nowNanos: Long = SystemClock.elapsedRealtimeNanos(),
    ): BenchmarkSegmentSummary? {
        val segment = activeSegment ?: return null
        activeSegment = null
        val summary = segment.summary(counters, nowNanos)
        Log.i(TAG, "SEGMENT_STOP ${summary.toLogString()}")
        return summary
    }

    fun record(sample: DetectionSample) {
        activeSegment?.record(sample)
    }

    fun updateRuntime(runtime: BenchmarkRuntimeInfo) {
        activeSegment?.updateRuntime(runtime)
    }

    fun recordVisibleBoxAge(frameReceivedElapsedNanos: Long, nowNanos: Long) {
        activeSegment?.recordVisibleBoxAge(frameReceivedElapsedNanos, nowNanos)
    }

    fun snapshot(
        counters: FrameCounters,
        nowNanos: Long = SystemClock.elapsedRealtimeNanos(),
    ): BenchmarkSegmentSummary? = activeSegment?.summary(counters, nowNanos)

    fun reportIfDue(
        counters: FrameCounters,
        nowNanos: Long = SystemClock.elapsedRealtimeNanos(),
    ) {
        val segment = activeSegment ?: return
        if (nowNanos - lastReportNanos < REPORT_INTERVAL_NANOS) return
        lastReportNanos = nowNanos
        Log.i(TAG, "SEGMENT_PROGRESS ${segment.summary(counters, nowNanos).toLogString()}")
    }

    private companion object {
        const val TAG = "ParcelBenchmark"
        const val REPORT_INTERVAL_NANOS = 5_000_000_000L
    }
}

data class DetectionSample(
    val frameSequence: Long,
    val cameraTimestampNanos: Long,
    val frameReceivedElapsedNanos: Long,
    val ocrStartedElapsedNanos: Long,
    val ocrFinishedElapsedNanos: Long,
    val ocrProcessingTimeMs: Long,
    val matchFinishedElapsedNanos: Long,
    val mappingFinishedElapsedNanos: Long,
    val boxPublishedElapsedNanos: Long?,
    val isMatch: Boolean,
    val matchingProcessingTimeNanos: Long? = null,
    val matchedTargetIndices: Set<Int> = emptySet(),
) {
    val matchingProcessingTimeMicros: Long?
        get() = matchingProcessingTimeNanos?.let { (it + 999L) / 1_000L }

    /** 从 ImageAnalysis 收到帧到 Compose 状态发布；不包含传感器和 Preview 显示队列延迟。 */
    val boxAgeAtPublishMs: Long?
        get() = boxPublishedElapsedNanos?.let {
            ((it - frameReceivedElapsedNanos).coerceAtLeast(0L)) / 1_000_000L
        }
}

data class BenchmarkStatistics(
    val median: Double,
    val p90: Long,
    val average: Double,
    val min: Long,
    val max: Long,
) {
    companion object {
        fun from(values: List<Long>): BenchmarkStatistics? {
            if (values.isEmpty()) return null
            val sorted = values.sorted()
            val middle = sorted.size / 2
            val median = if (sorted.size % 2 == 0) {
                (sorted[middle - 1].toDouble() + sorted[middle].toDouble()) / 2.0
            } else {
                sorted[middle].toDouble()
            }
            return BenchmarkStatistics(
                median = median,
                p90 = sorted[(kotlin.math.ceil(sorted.size * 0.9).toInt() - 1).coerceAtLeast(0)],
                average = values.map(Long::toDouble).average(),
                min = sorted.first(),
                max = sorted.last(),
            )
        }
    }
}
