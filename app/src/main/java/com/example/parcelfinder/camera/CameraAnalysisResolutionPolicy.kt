package com.example.parcelfinder.camera

import android.util.Size
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy

data class AnalysisDimensions(val width: Int, val height: Int)

/** Phase 8B: 从当前 Camera2 后置镜头的连续 YUV 输出中选档，不依赖设备品牌或型号。 */
object CameraAnalysisResolutionPolicy {
    /** rank=0 为最高档；若真机不能实时运行，只需依次提高 rank。 */
    const val CANDIDATE_RANK = 0

    fun orderedDimensions(sizes: List<AnalysisDimensions>): List<AnalysisDimensions> = sizes.asSequence()
        .filter { it.width > 0 && it.height > 0 }
        .distinct()
        .sortedWith(
            compareByDescending<AnalysisDimensions> { it.width.toLong() * it.height }
                .thenByDescending { it.width },
        )
        .toList()

    fun orderedCandidates(sizes: Array<Size>): List<Size> = orderedDimensions(
        sizes.map { AnalysisDimensions(it.width, it.height) },
    ).map { Size(it.width, it.height) }

    fun requestedDimensions(
        sizes: List<AnalysisDimensions>,
        rank: Int = CANDIDATE_RANK,
    ): AnalysisDimensions? = orderedDimensions(sizes).getOrNull(rank)

    fun requestedSize(sizes: Array<Size>, rank: Int = CANDIDATE_RANK): Size? =
        orderedCandidates(sizes).getOrNull(rank)

    fun selector(requestedSize: Size): ResolutionSelector = ResolutionSelector.Builder()
        // YUV getOutputSizes 属于常规连续流；不纳入高分辨率 still-capture 专用尺寸。
        .setAllowedResolutionMode(ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION)
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .setResolutionStrategy(
            ResolutionStrategy(
                requestedSize,
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
            ),
        )
        .build()
}

data class AnalysisResolutionInfo(
    val requested: Size,
    val selectedByCameraX: Size?,
    val previewSelectedByCameraX: Size?,
)
