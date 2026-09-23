package com.example.parcelfinder.ui.camera

import android.graphics.Rect
import android.graphics.RectF
import androidx.annotation.OptIn
import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.CoordinateTransform
import androidx.camera.view.transform.OutputTransform

data class PreviewBoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float
        get() = right - left

    val height: Float
        get() = bottom - top

    /** 将框限制在 Preview 内，避免屏幕边缘坐标造成负尺寸或越界绘制。 */
    fun clippedTo(previewWidth: Int, previewHeight: Int): PreviewBoundingBox? {
        if (previewWidth <= 0 || previewHeight <= 0) return null
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
            return null
        }

        val sortedLeft = minOf(left, right)
        val sortedTop = minOf(top, bottom)
        val sortedRight = maxOf(left, right)
        val sortedBottom = maxOf(top, bottom)
        val clippedLeft = sortedLeft.coerceIn(0f, previewWidth.toFloat())
        val clippedTop = sortedTop.coerceIn(0f, previewHeight.toFloat())
        val clippedRight = sortedRight.coerceIn(0f, previewWidth.toFloat())
        val clippedBottom = sortedBottom.coerceIn(0f, previewHeight.toFloat())

        if (clippedRight <= clippedLeft || clippedBottom <= clippedTop) return null
        return PreviewBoundingBox(
            left = clippedLeft,
            top = clippedTop,
            right = clippedRight,
            bottom = clippedBottom,
        )
    }
}

data class BoundingBoxMappingResult(
    val boundingBox: PreviewBoundingBox?,
)

/**
 * 将 ML Kit 返回的图像坐标映射到 PreviewView 坐标。
 *
 * source transform 来自当前 ImageProxy，并与 ML Kit 的旋转后完整图像坐标一致；target transform
 * 来自 PreviewView，包含共享 ViewPort、FILL_CENTER 的缩放与中心裁剪。因此无需在 UI 层重复实现
 * 容易出错的旋转、缩放和 crop offset 公式。
 */
@OptIn(markerClass = [TransformExperimental::class])
class BoundingBoxCoordinateMapper {
    fun mapRectToPreview(
        sourceBoundingBox: Rect,
        sourceTransform: OutputTransform,
        previewTransform: OutputTransform,
        previewWidth: Int,
        previewHeight: Int,
    ): BoundingBoxMappingResult {
        val mappedBox = runCatching {
            val coordinateTransform = CoordinateTransform(sourceTransform, previewTransform)
            RectF(sourceBoundingBox).also { rect ->
                coordinateTransform.mapRect(rect)
            }.let { rect ->
                PreviewBoundingBox(
                    left = rect.left,
                    top = rect.top,
                    right = rect.right,
                    bottom = rect.bottom,
                ).clippedTo(previewWidth, previewHeight)
            }
        }.getOrNull()

        return BoundingBoxMappingResult(
            boundingBox = mappedBox,
        )
    }
}
