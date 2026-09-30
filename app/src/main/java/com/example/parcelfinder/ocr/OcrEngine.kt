package com.example.parcelfinder.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import android.media.Image

/**
 * OCR 引擎统一接口。
 *
 * Camera 和 UI 层只依赖此接口，后续可以替换为 PP-OCR 或自定义 ParcelOCR，
 * 不需要重写 Camera 页面和帧处理流程。
 */
interface OcrEngine : AutoCloseable {
    fun process(
        input: OcrInput,
        callback: (Result<OcrResult>) -> Unit,
    )
}

sealed interface OcrInput {
    data class CameraFrame(
        val image: Image,
        val rotationDegrees: Int,
    ) : OcrInput

    data class BitmapImage(
        val bitmap: Bitmap,
        val rotationDegrees: Int = 0,
    ) : OcrInput
}

data class OcrResult(
    val text: String,
    val elements: List<OcrTextElement>,
    val processingTimeMs: Long,
    /** Optional ML Kit hierarchy for screenshot extraction/ephemeral Debug diagnostics. */
    val blocks: List<OcrTextBlock> = emptyList(),
)

data class OcrTextBlock(
    val text: String,
    val boundingBox: Rect?,
    val lines: List<OcrTextLine>,
    val geometry: OcrBounds? = null,
)

data class OcrTextLine(
    val text: String,
    val boundingBox: Rect?,
    val elements: List<OcrTextElement>,
    val geometry: OcrBounds? = null,
)

data class OcrTextElement(
    val text: String,
    val boundingBox: Rect?,
    val geometry: OcrBounds? = null,
)

/** Android-free geometry copy for deterministic screenshot reconstruction tests. */
data class OcrBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}
