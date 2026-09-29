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
    DENSE_A_5_TARGETS,
    DENSE_B_10_TARGETS,
    DENSE_C_20_TARGETS,
    DENSE_D_NEGATIVE,
    REAL_BASELINE,
    REAL_DISTANCE,
    REAL_ANGLE,
    REAL_GLARE,
    REAL_CLUTTER,
    REAL_MULTI_PARCEL,
    REAL_MOVING,
    REAL_PARTIAL_OCCLUSION,
    REAL_NEGATIVE,
}

data class DenseShelfFixtureSpec(val expectedTargets: Int, val visibleLabels: Int)

fun BenchmarkScenario.denseShelfSpec(): DenseShelfFixtureSpec? = when (this) {
    BenchmarkScenario.DENSE_A_5_TARGETS -> DenseShelfFixtureSpec(5, 15)
    BenchmarkScenario.DENSE_B_10_TARGETS -> DenseShelfFixtureSpec(10, 30)
    BenchmarkScenario.DENSE_C_20_TARGETS -> DenseShelfFixtureSpec(20, 50)
    BenchmarkScenario.DENSE_D_NEGATIVE -> DenseShelfFixtureSpec(20, 30)
    else -> null
}

/** 只包含设备性能元数据；不包含 OCR 原文、目标码或相机图片。 */
data class BenchmarkRuntimeInfo(
    val resolutionMode: String = "UNKNOWN",
    val tier: Int? = null,
    val actualAnalysis: AnalysisDimensions? = null,
    val cameraErrorEvents: Long = 0L,
)

/** 只保留当前人工测试段的样本；超过上限时明确标记截断，不会无限占用内存。 */
class BenchmarkSegment(
    val id: String,
    val intervalMs: Long,
    val type: BenchmarkTestType,
    val startElapsedNanos: Long,
    private val startingCounters: FrameCounters,
    val scenario: BenchmarkScenario = BenchmarkScenario.BASELINE,
    val target: String = "",
    val targetCount: Int = 0,
    val runtimeAtStart: BenchmarkRuntimeInfo = BenchmarkRuntimeInfo(),
) {
    private val detections = ArrayDeque<DetectionSample>()
    private val visibleBoxAges = ArrayDeque<Long>()
    private var matchCount = 0L
    private var noMatchCount = 0L
    private var droppedDetectionSamples = 0L
    private var droppedVisibleAgeSamples = 0L
    private val foundTargetIndices = mutableSetOf<Int>()
    private var currentRuntime = runtimeAtStart

    fun updateRuntime(runtime: BenchmarkRuntimeInfo) {
        currentRuntime = runtime
    }

    fun record(sample: DetectionSample) {
        if (sample.frameReceivedElapsedNanos < startElapsedNanos) return
        if (sample.isMatch) matchCount++ else noMatchCount++
        foundTargetIndices.addAll(sample.matchedTargetIndices.filter { it in 0 until targetCount })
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
            targetCount = targetCount,
            visibleLabelCount = scenario.denseShelfSpec()?.visibleLabels,
            uniqueTargetsFound = foundTargetIndices.size,
            matchingProcessingMicros = BenchmarkStatistics.from(
                detections.mapNotNull { it.matchingProcessingTimeMicros },
            ),
            busyRatio = if (counters.received > startingCounters.received) {
                (counters.skippedBusy - startingCounters.skippedBusy).coerceAtLeast(0L).toDouble() /
                    (counters.received - startingCounters.received)
            } else 0.0,
            runtimeStart = runtimeAtStart,
            runtimeEnd = currentRuntime,
            cameraErrorEvents = (currentRuntime.cameraErrorEvents - runtimeAtStart.cameraErrorEvents).coerceAtLeast(0L),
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
    val targetCount: Int,
    val visibleLabelCount: Int?,
    val uniqueTargetsFound: Int,
    val matchingProcessingMicros: BenchmarkStatistics?,
    val busyRatio: Double,
    val runtimeStart: BenchmarkRuntimeInfo,
    val runtimeEnd: BenchmarkRuntimeInfo,
    val cameraErrorEvents: Long,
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
            "targetCount=$targetCount visibleLabels=${visibleLabelCount ?: "unknown"} " +
            "matchFrames=$matchCount noMatchFrames=$noMatchCount uniqueTargets=$uniqueTargetsFound " +
            "busyRatio=${(busyRatio * 100).oneDecimal()}% cameraErrors=$cameraErrorEvents " +
            "resolutionStart=${runtimeStart.toLogString()} resolutionEnd=${runtimeEnd.toLogString()} " +
            "ocrMs=${ocrProcessing.toLogString()} " +
            "matchingUs=${matchingProcessingMicros.toLogString()} " +
            "publishBoxAgeMs=${publishBoxAge.toLogString()} " +
            "visibleBoxAgeMs=${visibleBoxAge.toLogString()} " +
            "droppedDetection=$droppedDetectionSamples droppedVisibleAge=$droppedVisibleAgeSamples"
}

private fun BenchmarkStatistics?.toLogString(): String = this?.let {
    "p50=${it.median.oneDecimal()},p90=${it.p90},avg=${it.average.oneDecimal()},min=${it.min},max=${it.max}"
} ?: "none"

private fun BenchmarkRuntimeInfo.toLogString(): String =
    "$resolutionMode:${tier?.plus(1) ?: "unknown"}:${actualAnalysis?.let { "${it.width}x${it.height}" } ?: "unknown"}"

private fun Double.oneDecimal(): String = String.format(Locale.US, "%.1f", this)
