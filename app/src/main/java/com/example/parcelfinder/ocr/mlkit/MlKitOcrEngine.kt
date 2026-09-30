package com.example.parcelfinder.ocr.mlkit

import android.graphics.Rect
import android.os.SystemClock
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextBlock
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ocr.OcrTextLine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class MlKitOcrEngine : OcrEngine {
    private val recognizer: TextRecognizer = TextRecognition.getClient(
        TextRecognizerOptions.DEFAULT_OPTIONS,
    )

    override fun process(
        input: OcrInput,
        callback: (Result<OcrResult>) -> Unit,
    ) {
        val startedAt = SystemClock.elapsedRealtime()
        val inputImage = try {
            when (input) {
                is OcrInput.CameraFrame -> InputImage.fromMediaImage(
                    input.image,
                    input.rotationDegrees,
                )

                is OcrInput.BitmapImage -> InputImage.fromBitmap(
                    input.bitmap,
                    input.rotationDegrees,
                )
            }
        } catch (exception: Exception) {
            callback(Result.failure(exception))
            return
        }

        recognizer.process(inputImage)
            .addOnSuccessListener { recognizedText ->
                callback(
                    Result.success(
                        recognizedText.toOcrResult(
                            processingTimeMs = SystemClock.elapsedRealtime() - startedAt,
                            includeStructure = input is OcrInput.BitmapImage,
                        ),
                    ),
                )
            }
            .addOnFailureListener { exception ->
                callback(Result.failure(exception))
            }
    }

    override fun close() {
        recognizer.close()
    }
}

private fun Text.toOcrResult(processingTimeMs: Long, includeStructure: Boolean): OcrResult = OcrResult(
    text = text,
    elements = textBlocks.flatMap { block ->
        block.lines.flatMap { line ->
            line.elements.map { element ->
                OcrTextElement(
                    text = element.text,
                    boundingBox = element.boundingBox?.let(::Rect),
                )
            }
        }
    },
    processingTimeMs = processingTimeMs,
    // Camera keeps its existing flattened result path; screenshot import alone needs hierarchy.
    blocks = if (includeStructure) textBlocks.map { block ->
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
                            element.text,
                            element.boundingBox?.let(::Rect),
                            element.boundingBox?.let { OcrBounds(it.left, it.top, it.right, it.bottom) },
                        )
                    },
                )
            },
        )
    } else emptyList(),
)
