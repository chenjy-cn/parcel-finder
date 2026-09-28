package com.example.parcelfinder.camera

import android.util.Size
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy

data class AnalysisDimensions(val width: Int, val height: Int)

/** 从当前 Camera2 后置镜头的连续 YUV 输出中选档，不依赖设备品牌或型号。 */
object CameraAnalysisResolutionPolicy {
    const val MAX_SINGLE_STREAM_FRAME_DURATION_NS = 100_000_000L

    fun orderedDimensions(sizes: List<AnalysisDimensions>): List<AnalysisDimensions> {
        val valid = sizes.filter { it.width > 0 && it.height > 0 }.distinct()
        // CameraX 常规 Selector 首选 4:3 / 16:9；极少数设备若没有这些比例，仍保留其真实输出。
        val commonAspect = valid.filter { isCommonAspectRatio(it) }
        return (commonAspect.ifEmpty { valid }).asSequence()
        .distinct()
        .sortedWith(
            compareByDescending<AnalysisDimensions> { it.width.toLong() * it.height }
                .thenByDescending { it.width },
        )
        .toList()
    }

    fun orderedCandidates(sizes: Array<Size>): List<Size> = orderedDimensions(
        sizes.map { AnalysisDimensions(it.width, it.height) },
    ).map { Size(it.width, it.height) }

    fun requestedDimensions(
        sizes: List<AnalysisDimensions>,
        rank: Int = 0,
    ): AnalysisDimensions? = orderedDimensions(sizes).getOrNull(rank)

    fun requestedSize(sizes: Array<Size>, rank: Int = 0): Size? =
        orderedCandidates(sizes).getOrNull(rank)

    fun selector(requestedSize: Size): ResolutionSelector = ResolutionSelector.Builder()
        // YUV getOutputSizes 属于常规连续流；不纳入高分辨率 still-capture 专用尺寸。
        .setAllowedResolutionMode(ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION)
        .setAspectRatioStrategy(
            if (isCloserTo16By9(AnalysisDimensions(requestedSize.width, requestedSize.height))) {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            },
        )
        .setResolutionStrategy(
            ResolutionStrategy(
                requestedSize,
                // 每个 Tier 必须独立尝试；失败由 Controller 逐档处理。
                ResolutionStrategy.FALLBACK_RULE_NONE,
            ),
        )
        .setResolutionFilter { supportedSizes, _ ->
            // 只尝试当前 Tier；由 CameraController 处理组合不支持时的下一档回退。
            supportedSizes.filter { it == requestedSize }
        }
        .build()

    /** Preview 与 Analysis 请求相同比例，避免 ViewPort 在两条不同 FOV 的流上再次裁剪。 */
    fun previewSelector(analysisSize: Size): ResolutionSelector = ResolutionSelector.Builder()
        .setAspectRatioStrategy(
            if (isCloserTo16By9(AnalysisDimensions(analysisSize.width, analysisSize.height))) {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            },
        )
        .build()

    fun hasMatchingStreamAspect(analysis: AnalysisDimensions, preview: AnalysisDimensions): Boolean {
        if (analysis.width <= 0 || analysis.height <= 0 || preview.width <= 0 || preview.height <= 0) {
            return false
        }
        return kotlin.math.abs(
            analysis.width.toDouble() / analysis.height -
                preview.width.toDouble() / preview.height,
        ) < ASPECT_MATCH_TOLERANCE
    }

    private fun isCommonAspectRatio(size: AnalysisDimensions): Boolean {
        val ratio = size.width.toDouble() / size.height
        return kotlin.math.abs(ratio - 4.0 / 3.0) < 0.04 ||
            kotlin.math.abs(ratio - 16.0 / 9.0) < 0.04
    }

    private fun isCloserTo16By9(size: AnalysisDimensions): Boolean {
        val ratio = size.width.toDouble() / size.height
        return kotlin.math.abs(ratio - 16.0 / 9.0) <
            kotlin.math.abs(ratio - 4.0 / 3.0)
    }

    private const val ASPECT_MATCH_TOLERANCE = 0.04
}

data class AnalysisResolutionInfo(
    val requested: Size,
    val selectedByCameraX: Size?,
    val previewSelectedByCameraX: Size?,
)
