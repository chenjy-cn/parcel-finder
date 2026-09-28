package com.example.parcelfinder.domain.feedback

import com.example.parcelfinder.domain.pickup.SearchTarget

/** 每个目标独立沿用原单目标状态机，同一帧聚合为至多一次硬件反馈。 */
class MultiTargetFoundFeedback(
    private val controllers: MutableMap<String, FoundFeedbackController> = mutableMapOf(),
) {
    fun resetForSession(sessionId: Long, targets: List<SearchTarget>) {
        controllers.clear()
        targets.forEach { target ->
            controllers[target.id] = FoundFeedbackController().also {
                it.resetForSession(sessionId, target.id)
            }
        }
    }

    fun restore(snapshots: List<FoundFeedbackSnapshot>) {
        controllers.clear()
        snapshots.forEach { snapshot ->
            controllers[snapshot.target] = FoundFeedbackController(initialSnapshot = snapshot)
        }
    }

    fun update(
        sessionId: Long,
        targets: List<SearchTarget>,
        matchedIds: Set<String>,
        nowElapsedMs: Long,
    ): Boolean {
        var vibrate = false
        val activeIds = targets.mapTo(mutableSetOf()) { it.id }
        controllers.keys.retainAll(activeIds)
        targets.forEach { target ->
            val controller = controllers.getOrPut(target.id) { FoundFeedbackController() }
            if (target.id in matchedIds) {
                vibrate = controller.onMatch(sessionId, target.id, nowElapsedMs) || vibrate
            } else {
                controller.onNoMatch(sessionId, target.id, nowElapsedMs)
            }
        }
        return vibrate
    }

    fun states(): Map<String, FoundFeedbackState> = controllers.mapValues { it.value.snapshot().state }

    fun snapshots(): List<FoundFeedbackSnapshot> = controllers.values.map { it.snapshot() }

    fun clear() = controllers.clear()
}
