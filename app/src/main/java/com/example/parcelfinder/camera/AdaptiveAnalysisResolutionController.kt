package com.example.parcelfinder.camera

enum class ResolutionState { CALIBRATING, STABLE, DOWNGRADING }

sealed interface AnalysisResolutionMode {
    data object Auto : AnalysisResolutionMode
    data class ForceTier(val index: Int) : AnalysisResolutionMode
}

data class ResolutionPerformanceWindow(
    val durationMs: Long,
    val framesReceived: Long,
    val ocrProcessed: Long,
    val ocrFailures: Long,
    val busySkipped: Long,
    val intervalSkipped: Long,
    val ocrProcessingTimesMs: List<Long>,
) {
    val ocrRate: Double
        get() = if (durationMs > 0) ocrProcessed * 1_000.0 / durationMs else 0.0

    val busyRatio: Double
        get() = if (framesReceived > 0) busySkipped.toDouble() / framesReceived else 0.0

    val medianMs: Long?
        get() = percentile(0.50)

    val p90Ms: Long?
        get() = percentile(0.90)

    private fun percentile(fraction: Double): Long? {
        if (ocrProcessingTimesMs.isEmpty()) return null
        val ordered = ocrProcessingTimesMs.sorted()
        val index = kotlin.math.ceil(fraction * ordered.size).toInt().coerceAtLeast(1) - 1
        return ordered[index]
    }
}

/** 可测试的纯状态机；只使用 Pipeline 性能，绝不将 Match/No-match 当作降档信号。 */
class AdaptiveAnalysisResolutionController(
    val candidates: List<AnalysisDimensions>,
    initialTier: Int,
    mode: AnalysisResolutionMode = AnalysisResolutionMode.Auto,
    private val config: Config = Config(),
) {
    data class Config(
        val evaluationWindowMs: Long = 5_000L,
        val cooldownMs: Long = 12_000L,
        val overloadWindowsRequired: Int = 2,
        val severeP90Ms: Long = 1_200L,
        val minimumUsableOcrRate: Double = 1.25,
        val highBusyRatio: Double = 0.90,
        val minimumFramesForRateCheck: Long = 10L,
        val failureThreshold: Long = 3L,
    )

    init {
        require(candidates.isNotEmpty())
        require(initialTier in candidates.indices)
    }

    var currentTier: Int = initialTier
        private set
    var state: ResolutionState = ResolutionState.CALIBRATING
        private set
    var mode: AnalysisResolutionMode = mode
        private set
    var consecutiveStableWindows: Int = 0
        private set
    private var overloadWindowCount = 0
    private var lastDowngradeElapsedMs = Long.MIN_VALUE

    fun requestedSize(): AnalysisDimensions = candidates[currentTier]

    /** Bind 失败时逐档回退；最后一档失败则交由 UI 报告 Camera 错误。 */
    fun onBindFailure(): Boolean = moveDownOneTier(nowMs = null)

    fun onBindSucceeded() {
        state = ResolutionState.CALIBRATING
        overloadWindowCount = 0
        consecutiveStableWindows = 0
    }

    fun setMode(next: AnalysisResolutionMode): Boolean {
        val nextTier = when (next) {
            AnalysisResolutionMode.Auto -> currentTier
            is AnalysisResolutionMode.ForceTier -> next.index
        }
        if (nextTier !in candidates.indices) return false
        val changed = mode != next || currentTier != nextTier
        mode = next
        currentTier = nextTier
        state = ResolutionState.CALIBRATING
        overloadWindowCount = 0
        consecutiveStableWindows = 0
        return changed
    }

    /** 返回 true 表示需要 rebind；一个窗口不会导致降档。 */
    fun evaluate(window: ResolutionPerformanceWindow, nowMs: Long): Boolean {
        if (mode != AnalysisResolutionMode.Auto) {
            state = ResolutionState.STABLE
            return false
        }
        if (window.durationMs < config.evaluationWindowMs ||
            window.framesReceived < config.minimumFramesForRateCheck
        ) return false

        val overloaded = (window.p90Ms ?: 0L) >= config.severeP90Ms ||
            (window.ocrRate < config.minimumUsableOcrRate &&
                window.busyRatio >= config.highBusyRatio) ||
            window.ocrFailures >= config.failureThreshold
        overloadWindowCount = if (overloaded) overloadWindowCount + 1 else 0
        consecutiveStableWindows = if (overloaded) 0 else consecutiveStableWindows + 1

        if (overloadWindowCount >= config.overloadWindowsRequired &&
            (lastDowngradeElapsedMs == Long.MIN_VALUE ||
                nowMs - lastDowngradeElapsedMs >= config.cooldownMs)
        ) {
            return moveDownOneTier(nowMs)
        }
        state = ResolutionState.STABLE
        return false
    }

    private fun moveDownOneTier(nowMs: Long?): Boolean {
        if (currentTier == candidates.lastIndex) {
            state = ResolutionState.STABLE
            return false
        }
        currentTier++
        if (mode is AnalysisResolutionMode.ForceTier) {
            // 强制档无法绑定时，UI 所示强制档应与真正绑定的回退档一致。
            mode = AnalysisResolutionMode.ForceTier(currentTier)
        }
        state = ResolutionState.DOWNGRADING
        overloadWindowCount = 0
        consecutiveStableWindows = 0
        if (nowMs != null) lastDowngradeElapsedMs = nowMs
        return true
    }
}
