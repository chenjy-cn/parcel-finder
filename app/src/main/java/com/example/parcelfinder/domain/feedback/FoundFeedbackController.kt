package com.example.parcelfinder.domain.feedback

object FoundFeedbackConfig {
    const val FOUND_HOLD_MS = 800L
}

enum class FoundFeedbackState { SEARCHING, FOUND }

/** 可放入 SavedStateHandle 的轻量快照；时间使用同一次开机内的 elapsedRealtime 毫秒。 */
data class FoundFeedbackSnapshot(
    val sessionId: Long = 0L,
    val target: String = "",
    val state: FoundFeedbackState = FoundFeedbackState.SEARCHING,
    val foundUntilElapsedMs: Long = 0L,
)

/** 只决定是否发生新的 SEARCHING → FOUND；不接触 Android 震动硬件。 */
class FoundFeedbackController(
    private val foundHoldMs: Long = FoundFeedbackConfig.FOUND_HOLD_MS,
    initialSnapshot: FoundFeedbackSnapshot = FoundFeedbackSnapshot(),
) {
    init {
        require(foundHoldMs > 0L)
    }

    private var current = initialSnapshot

    fun onMatch(sessionId: Long, target: String, nowElapsedMs: Long): Boolean {
        ensureIdentity(sessionId, target)
        val shouldNotify = current.state != FoundFeedbackState.FOUND
        current = current.copy(
            state = FoundFeedbackState.FOUND,
            foundUntilElapsedMs = nowElapsedMs + foundHoldMs,
        )
        return shouldNotify
    }

    fun onNoMatch(sessionId: Long, target: String, nowElapsedMs: Long) {
        ensureIdentity(sessionId, target)
        if (current.state == FoundFeedbackState.FOUND &&
            nowElapsedMs >= current.foundUntilElapsedMs
        ) {
            current = current.copy(
                state = FoundFeedbackState.SEARCHING,
                foundUntilElapsedMs = 0L,
            )
        }
    }

    fun resetForSession(sessionId: Long, target: String) {
        current = FoundFeedbackSnapshot(sessionId = sessionId, target = target)
    }

    fun reset() {
        current = FoundFeedbackSnapshot()
    }

    fun snapshot(): FoundFeedbackSnapshot = current

    private fun ensureIdentity(sessionId: Long, target: String) {
        if (current.sessionId != sessionId || current.target != target) {
            resetForSession(sessionId, target)
        }
    }
}
