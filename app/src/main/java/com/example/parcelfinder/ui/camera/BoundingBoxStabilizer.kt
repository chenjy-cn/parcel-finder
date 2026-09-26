package com.example.parcelfinder.ui.camera

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** 仅作用于 Preview 坐标，不改变 OCR 原始框或 CameraX 坐标变换。 */
data class BoundingBoxStabilizerConfig(
    val smallCenterDistanceRatio: Float = 0.10f,
    val smallSizeChangeRatio: Float = 0.10f,
    val smallMinimumIou: Float = 0.70f,
    val jumpCenterDistanceRatio: Float = 0.60f,
    val jumpSizeChangeRatio: Float = 0.45f,
    val jumpMaximumIou: Float = 0.08f,
    val smallNewBoxWeight: Float = 0.35f,
    val mediumNewBoxWeight: Float = 0.80f,
    val reacquisitionGapMs: Long = 400L,
) {
    init {
        require(smallCenterDistanceRatio in 0f..jumpCenterDistanceRatio)
        require(smallSizeChangeRatio in 0f..jumpSizeChangeRatio)
        require(smallMinimumIou in 0f..1f && jumpMaximumIou in 0f..smallMinimumIou)
        require(smallNewBoxWeight in 0f..1f && mediumNewBoxWeight in smallNewBoxWeight..1f)
        require(reacquisitionGapMs > 0L)
    }
}

/** 同一搜索目标的短时视觉稳定器。No Match 与红框 Hold 由调用方处理。 */
class BoundingBoxStabilizer(
    private val config: BoundingBoxStabilizerConfig = BoundingBoxStabilizerConfig(),
) {
    private var displayedBox: PreviewBoundingBox? = null
    private var targetIdentity: String? = null
    private var lastMatchTimeMs: Long? = null

    fun update(
        rawBox: PreviewBoundingBox?,
        nowMs: Long,
        target: String,
    ): PreviewBoundingBox? {
        // 缺失检测不推进内部状态，也绝不制造可显示的框。
        if (rawBox == null) return null
        if (!rawBox.isValid()) {
            reset()
            return null
        }

        val previous = displayedBox
        val lastMatch = lastMatchTimeMs
        val mustAcquire = previous == null || targetIdentity != target || lastMatch == null ||
            nowMs < lastMatch || nowMs - lastMatch >= config.reacquisitionGapMs
        if (mustAcquire) return acquire(rawBox, nowMs, target)

        val previousBox = checkNotNull(previous)
        val centerDistanceRatio = centerDistanceRatio(previousBox, rawBox)
        val sizeChangeRatio = sizeChangeRatio(previousBox, rawBox)
        val iou = intersectionOverUnion(previousBox, rawBox)
        val next = when {
            centerDistanceRatio >= config.jumpCenterDistanceRatio ||
                sizeChangeRatio >= config.jumpSizeChangeRatio ||
                iou <= config.jumpMaximumIou -> rawBox

            centerDistanceRatio <= config.smallCenterDistanceRatio &&
                sizeChangeRatio <= config.smallSizeChangeRatio &&
                iou >= config.smallMinimumIou ->
                previousBox.blendTowards(rawBox, config.smallNewBoxWeight)

            else -> previousBox.blendTowards(rawBox, config.mediumNewBoxWeight)
        }
        displayedBox = if (next.isValid()) next else rawBox
        lastMatchTimeMs = nowMs
        return displayedBox
    }

    fun reset() {
        displayedBox = null
        targetIdentity = null
        lastMatchTimeMs = null
    }

    private fun acquire(
        box: PreviewBoundingBox,
        nowMs: Long,
        target: String,
    ): PreviewBoundingBox {
        displayedBox = box
        targetIdentity = target
        lastMatchTimeMs = nowMs
        return box
    }

    private fun centerDistanceRatio(a: PreviewBoundingBox, b: PreviewBoundingBox): Float {
        val distance = hypot(
            ((a.left + a.right) - (b.left + b.right)) / 2f,
            ((a.top + a.bottom) - (b.top + b.bottom)) / 2f,
        )
        val referenceDiagonal = max(hypot(a.width, a.height), hypot(b.width, b.height))
        return distance / referenceDiagonal
    }

    private fun sizeChangeRatio(a: PreviewBoundingBox, b: PreviewBoundingBox): Float = max(
        abs(a.width - b.width) / a.width,
        abs(a.height - b.height) / a.height,
    )

    private fun intersectionOverUnion(a: PreviewBoundingBox, b: PreviewBoundingBox): Float {
        val overlapWidth = (minOf(a.right, b.right) - maxOf(a.left, b.left)).coerceAtLeast(0f)
        val overlapHeight = (minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)).coerceAtLeast(0f)
        val intersection = overlapWidth * overlapHeight
        val union = a.width * a.height + b.width * b.height - intersection
        return if (union > 0f) intersection / union else 0f
    }

    private fun PreviewBoundingBox.blendTowards(
        newer: PreviewBoundingBox,
        newWeight: Float,
    ): PreviewBoundingBox = PreviewBoundingBox(
        left = left + (newer.left - left) * newWeight,
        top = top + (newer.top - top) * newWeight,
        right = right + (newer.right - right) * newWeight,
        bottom = bottom + (newer.bottom - bottom) * newWeight,
    )

    private fun PreviewBoundingBox.isValid(): Boolean =
        left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
            width > 0f && height > 0f
}
