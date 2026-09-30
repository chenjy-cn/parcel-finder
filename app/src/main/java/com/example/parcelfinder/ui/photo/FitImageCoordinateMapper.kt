package com.example.parcelfinder.ui.photo

import kotlin.math.min

/** OCR 与 UI 都使用已按 EXIF 旋正的同一 Bitmap；此类只负责 ContentScale.Fit 的视图映射。 */
data class PhotoRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

class FitImageCoordinateMapper(
    imageWidth: Int,
    imageHeight: Int,
    viewWidth: Int,
    viewHeight: Int,
) {
    init {
        require(imageWidth > 0 && imageHeight > 0 && viewWidth > 0 && viewHeight > 0)
    }

    val scale: Float = min(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
    val offsetX: Float = (viewWidth - imageWidth * scale) / 2f
    val offsetY: Float = (viewHeight - imageHeight * scale) / 2f

    fun map(rect: PhotoRect): PhotoRect = PhotoRect(
        left = offsetX + rect.left * scale,
        top = offsetY + rect.top * scale,
        right = offsetX + rect.right * scale,
        bottom = offsetY + rect.bottom * scale,
    )
}
