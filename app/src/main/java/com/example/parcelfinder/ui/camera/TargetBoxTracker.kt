package com.example.parcelfinder.ui.camera

/** 每个目标独立的 Preview-space smoothing 与 400ms Box Hold。运行时对象不持久化。 */
class TargetBoxTracker(private val holdMs: Long = 400L) {
    data class VisibleBox(val targetId: String, val box: PreviewBoundingBox, val frameReceivedNanos: Long)

    private data class Entry(
        val stabilizer: BoundingBoxStabilizer,
        var raw: PreviewBoundingBox? = null,
        var visible: PreviewBoundingBox? = null,
        var frameReceivedNanos: Long = 0L,
        var holdUntilMs: Long = 0L,
    )

    private val entries = mutableMapOf<String, Entry>()

    fun update(
        targetId: String,
        raw: PreviewBoundingBox,
        nowMs: Long,
        frameReceivedNanos: Long,
        smoothingEnabled: Boolean = true,
    ) {
        val entry = entries.getOrPut(targetId) {
            Entry(BoundingBoxStabilizer(
                BoundingBoxStabilizerConfig(reacquisitionGapMs = holdMs),
            ))
        }
        entry.raw = raw
        entry.visible = if (smoothingEnabled) entry.stabilizer.update(raw, nowMs, targetId) else raw
        entry.frameReceivedNanos = frameReceivedNanos
        entry.holdUntilMs = nowMs + holdMs
    }

    fun expire(nowMs: Long) {
        entries.values.forEach { entry ->
            if (nowMs >= entry.holdUntilMs) {
                entry.visible = null
                entry.raw = null
                entry.stabilizer.reset()
            }
        }
        entries.entries.removeAll { it.value.visible == null }
    }

    fun visibleBoxes(): List<VisibleBox> = entries.mapNotNull { (id, entry) ->
        entry.visible?.let { VisibleBox(id, it, entry.frameReceivedNanos) }
    }

    fun rawBoxes(): List<VisibleBox> = entries.mapNotNull { (id, entry) ->
        entry.raw?.let { VisibleBox(id, it, entry.frameReceivedNanos) }
    }

    fun reset() {
        entries.values.forEach { it.stabilizer.reset() }
        entries.clear()
    }
}
