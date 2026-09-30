package com.example.parcelfinder.ocr.mlkit

import android.graphics.Rect
import android.os.SystemClock
import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextBlock
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ocr.OcrTextLine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions

/** Bundled, on-device Chinese recognizer for screenshot import only; Camera keeps Latin OCR. */
class MlKitChineseScreenshotOcrEngine : OcrEngine {
    private val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    override fun process(input: OcrInput, callback: (Result<OcrResult>) -> Unit) {
        if (input !is OcrInput.BitmapImage) {
            callback(Result.failure(IllegalArgumentException("Chinese screenshot OCR requires BitmapImage")))
            return
        }
        val startedAt = SystemClock.elapsedRealtime()
        val inputImage = try {
            InputImage.fromBitmap(input.bitmap, input.rotationDegrees)
        } catch (exception: Exception) {
            callback(Result.failure(exception))
            return
        }
        recognizer.process(inputImage)
            .addOnSuccessListener { text ->
                callback(Result.success(text.toScreenshotOcrResult(SystemClock.elapsedRealtime() - startedAt)))
            }
            .addOnFailureListener { exception -> callback(Result.failure(exception)) }
    }

    override fun close() = recognizer.close()
}

private fun Text.toScreenshotOcrResult(processingTimeMs: Long): OcrResult = OcrResult(
    text = text,
    elements = textBlocks.flatMap { block ->
        block.lines.flatMap { line ->
            line.elements.map { element ->
                OcrTextElement(element.text, element.boundingBox?.let(::Rect))
            }
        }
    },
    processingTimeMs = processingTimeMs,
    blocks = textBlocks.map { block ->
        OcrTextBlock(
            text = block.text,
            boundingBox = block.boundingBox?.let(::Rect),
            geometry = block.boundingBox?.let { OcrBounds(it.left, it.top, it.right, it.bottom) },
            lines = block.lines.map { line ->
                OcrTextLine(
                    text = line.text,
                    boundingBox = line.boundingBox?.let(::Rect),
                    geometry = line.boundingBox?.let { OcrBounds(it.left, it.top, it.right, it.bottom) },
                    elements = line.elements.map { element ->
                        OcrTextElement(
                            text = element.text,
                            boundingBox = element.boundingBox?.let(::Rect),
                            geometry = element.boundingBox?.let { OcrBounds(it.left, it.top, it.right, it.bottom) },
                        )
                    },
                )
            },
        )
    },
)
