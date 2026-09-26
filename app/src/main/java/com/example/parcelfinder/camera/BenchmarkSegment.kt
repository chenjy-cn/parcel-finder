package com.example.parcelfinder.camera

import java.util.Locale

enum class BenchmarkTestType { STATIC, MOVING }

/** 人工选择的场景标签；不包含相机图像或 OCR 文本。 */
enum class BenchmarkScenario {
    BASELINE,
    FULL_CODE,
    NEGATIVE_BOUNDARY,
    DISTANCE,
    SMALL_TEXT,
    ANGLE,
    LOW_LIGHT,
    GLARE,
    MOTION,
    MULTI_NUMBER,
    MULTI_LABEL,
    CLUTTER,
    REAL_PARCEL,
}

/** 只保留当前人工测试段的样本；超过上限时明确标记截断，不会无限占用内存。 */
class BenchmarkSegment(
    val id: String,
    val intervalMs: Long,
    val type: BenchmarkTestType,
    val startElapsedNanos: Long,
    private val startingCounters: FrameCounters,
    val scenario: BenchmarkScenario = BenchmarkScenario.BASELINE,
    val target: String = "",
) {
    private val detections = ArrayDeque<DetectionSample>()
    private val visibleBoxAges = ArrayDeque<Long>()
    private var matchCount = 0L
    private var noMatchCount = 0L
    private var droppedDetectionSamples = 0L
    private var droppedVisibleAgeSamples = 0L

    fun record(sample: DetectionSample) {
        if (sample.frameReceivedElapsedNanos < startElapsedNanos) return
        if (sample.isMatch) matchCount++ else noMatchCount++
        detections.addLast(sample)
        if (detections.size > MAX_DETECTION_SAMPLES) {
            detections.removeFirst()
            droppedDetectionSamples++
        }
    }

    fun recordVisibleBoxAge(frameReceivedElapsedNanos: Long, nowNanos: Long) {
        if (nowNanos < startElapsedNanos) return
        // 允许 Segment 刚开始时实际显示的旧匹配框，但无框时调用方不会传入样本。
        val ageMs = ((nowNanos - frameReceivedElapsedNanos).coerceAtLeast(0L)) / 1_000_000L
        visibleBoxAges.addLast(ageMs)
        if (visibleBoxAges.size > MAX_VISIBLE_AGE_SAMPLES) {
            visibleBoxAges.removeFirst()
            droppedVisibleAgeSamples++
        }
    }

    fun summary(counters: FrameCounters, nowNanos: Long): BenchmarkSegmentSummary {
        val durationSeconds = (nowNanos - startElapsedNanos).coerceAtLeast(0L) / 1_000_000_000.0
        val failed = (counters.failed - startingCounters.failed).coerceAtLeast(0L)
        val processed = matchCount + noMatchCount + failed
        return BenchmarkSegmentSummary(
            id = id,
            type = type,
            scenario = scenario,
            target = target,
            intervalMs = intervalMs,
            startElapsedNanos = startElapsedNanos,
            endElapsedNanos = nowNanos,
            durationSeconds = durationSeconds,
            framesReceived = (counters.received - startingCounters.received).coerceAtLeast(0L),
            ocrProcessed = processed,
            actualOcrRate = if (durationSeconds > 0.0) processed / durationSeconds else 0.0,
            intervalSkipped = (counters.skippedInterval - startingCounters.skippedInterval).coerceAtLeast(0L),
            busySkipped = (counters.skippedBusy - startingCounters.skippedBusy).coerceAtLeast(0L),
            ocrFailures = failed,
            matchCount = matchCount,
            noMatchCount = noMatchCount,
            ocrProcessing = BenchmarkStatistics.from(detections.map { it.ocrProcessingTimeMs }),
            publishBoxAge = BenchmarkStatistics.from(detections.mapNotNull { it.boxAgeAtPublishMs }),
            visibleBoxAge = BenchmarkStatistics.from(visibleBoxAges.toList()),
            droppedDetectionSamples = droppedDetectionSamples,
            droppedVisibleAgeSamples = droppedVisibleAgeSamples,
        )
    }

    private companion object {
        const val MAX_DETECTION_SAMPLES = 1_200
        const val MAX_VISIBLE_AGE_SAMPLES = 2_400
    }
}

data class BenchmarkSegmentSummary(
    val id: String,
    val type: BenchmarkTestType,
    val scenario: BenchmarkScenario,
    /** 仅用于当前 Debug UI；Logcat Summary 不输出取件码。 */
    val target: String,
    val intervalMs: Long,
    val startElapsedNanos: Long,
    val endElapsedNanos: Long,
    val durationSeconds: Double,
    val framesReceived: Long,
    val ocrProcessed: Long,
    val actualOcrRate: Double,
    val intervalSkipped: Long,
    val busySkipped: Long,
    val ocrFailures: Long,
    val matchCount: Long,
    val noMatchCount: Long,
    val ocrProcessing: BenchmarkStatistics?,
    val publishBoxAge: BenchmarkStatistics?,
    val visibleBoxAge: BenchmarkStatistics?,
    val droppedDetectionSamples: Long,
    val droppedVisibleAgeSamples: Long,
) {
    fun toLogString(): String =
        "id=$id type=$type scenario=$scenario intervalMs=$intervalMs startNs=$startElapsedNanos endNs=$endElapsedNanos " +
            "durationSec=${durationSeconds.oneDecimal()} framesReceived=$framesReceived " +
            "ocrProcessed=$ocrProcessed ocrHz=${actualOcrRate.oneDecimal()} " +
            "intervalSkipped=$intervalSkipped busySkipped=$busySkipped failures=$ocrFailures " +
            "match=$matchCount noMatch=$noMatchCount " +
            "ocrMs=${ocrProcessing.toLogString()} " +
            "publishBoxAgeMs=${publishBoxAge.toLogString()} " +
            "visibleBoxAgeMs=${visibleBoxAge.toLogString()} " +
            "droppedDetection=$droppedDetectionSamples droppedVisibleAge=$droppedVisibleAgeSamples"
}

private fun BenchmarkStatistics?.toLogString(): String = this?.let {
    "median=${it.median.oneDecimal()},avg=${it.average.oneDecimal()},min=${it.min},max=${it.max}"
} ?: "none"

private fun Double.oneDecimal(): String = String.format(Locale.US, "%.1f", this)
