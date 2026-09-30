package com.example.parcelfinder.ui.photo

import com.example.parcelfinder.domain.pickup.NoisyAlphanumericRecovery
import com.example.parcelfinder.domain.pickup.PickupCodeExtractor
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrResult
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

internal data class SuspiciousScreenshotRegion(
    val text: String,
    val bounds: OcrBounds,
    val score: Int,
)

internal object ScreenshotRoiPolicy {
    const val MAX_RECOVERY_ROIS = 8
    private val codeShape = Regex("[A-Za-z0-9]{2,12}\\s*[-–—－−]\\s*[A-Za-z0-9]{1,8}(?:\\s*[-–—－−]\\s*[A-Za-z0-9]{3,8})?")

    fun suspiciousRegions(
        result: OcrResult,
        extractor: PickupCodeExtractor,
        limit: Int = MAX_RECOVERY_ROIS,
    ): List<SuspiciousScreenshotRegion> {
        val regions = mutableListOf<SuspiciousScreenshotRegion>()
        if (result.blocks.isEmpty()) {
            result.elements.forEach { element ->
                val bounds = element.geometry ?: element.boundingBox?.let {
                    OcrBounds(it.left, it.top, it.right, it.bottom)
                }
                candidate(element.text, bounds, extractor, elementPriority = true)?.let(regions::add)
            }
        } else result.blocks.forEach { block ->
            block.lines.forEach { line ->
                val before = regions.size
                line.elements.forEach { element ->
                    val bounds = element.geometry ?: element.boundingBox?.let {
                        OcrBounds(it.left, it.top, it.right, it.bottom)
                    }
                    candidate(element.text, bounds, extractor, elementPriority = true)?.let(regions::add)
                }
                // A line crop is only a fallback when its Elements yielded no suspicious ROI.
                if (regions.size == before) {
                    val bounds = line.geometry ?: line.boundingBox?.let {
                        OcrBounds(it.left, it.top, it.right, it.bottom)
                    }
                    candidate(line.text, bounds, extractor, elementPriority = false)?.let(regions::add)
                }
            }
        }
        return regions.sortedByDescending { it.score }.take(limit)
    }

    /** Merge the two OCR geometries, skip already-resolved code areas, then enforce one shared cap. */
    fun ensembleRegions(
        results: List<OcrResult>,
        extractor: PickupCodeExtractor,
        highTargets: Set<String>,
    ): List<SuspiciousScreenshotRegion> {
        val resolvedBounds = results.flatMap { result -> resolvedHighBounds(result, extractor, highTargets) }
        val chosen = mutableListOf<SuspiciousScreenshotRegion>()
        results.flatMap { suspiciousRegions(it, extractor, limit = 32) }
            .sortedByDescending { it.score }
            .forEach { region ->
                val guessedTargets = NoisyAlphanumericRecovery.possibleIn(region.text).map { it.targetCode }
                if (guessedTargets.any { it in highTargets } ||
                    resolvedBounds.any { overlapOfSmaller(region.bounds, it) >= 0.55 } ||
                    chosen.any { overlapOfSmaller(region.bounds, it.bounds) >= 0.65 }) return@forEach
                if (chosen.size < MAX_RECOVERY_ROIS) chosen += region
            }
        return chosen
    }

    private fun resolvedHighBounds(
        result: OcrResult,
        extractor: PickupCodeExtractor,
        highTargets: Set<String>,
    ): List<OcrBounds> = result.blocks.flatMap { block ->
        block.lines.flatMap { line ->
            val elements = line.elements.mapNotNull { element ->
                val bounds = element.geometry ?: element.boundingBox?.let {
                    OcrBounds(it.left, it.top, it.right, it.bottom)
                }
                if (bounds != null && containsResolvedHigh(element.text, extractor, highTargets)) bounds else null
            }
            if (elements.isNotEmpty()) elements
            else {
                val bounds = line.geometry ?: line.boundingBox?.let {
                    OcrBounds(it.left, it.top, it.right, it.bottom)
                }
                if (bounds != null && containsResolvedHigh(line.text, extractor, highTargets)) listOf(bounds)
                else emptyList()
            }
        }
    }

    private fun containsResolvedHigh(text: String, extractor: PickupCodeExtractor, targets: Set<String>): Boolean =
        targets.isNotEmpty() && extractor.extract(OcrResult(text, emptyList(), 0)).any {
            it.targetCode in targets && it.confidence == ExtractionConfidence.HIGH
        }

    private fun overlapOfSmaller(a: OcrBounds, b: OcrBounds): Double {
        val width = (minOf(a.right, b.right) - maxOf(a.left, b.left)).coerceAtLeast(0)
        val height = (minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)).coerceAtLeast(0)
        val smaller = minOf(a.width.toLong() * a.height, b.width.toLong() * b.height)
        return if (smaller <= 0) 0.0 else width.toLong() * height / smaller.toDouble()
    }

    private fun candidate(
        text: String,
        bounds: OcrBounds?,
        extractor: PickupCodeExtractor,
        elementPriority: Boolean,
    ): SuspiciousScreenshotRegion? {
        if (bounds == null || bounds.width <= 0 || bounds.height <= 0 || text.length > 120) return null
        if (text.none { it in 'A'..'Z' || it in 'a'..'z' } || text.count(Char::isDigit) < 4 ||
            !codeShape.containsMatchIn(text)) return null
        val noisyEvidence = NoisyAlphanumericRecovery.possibleIn(text)
        // Do not re-OCR clean, already extractable code Elements merely because they contain a dash.
        if (noisyEvidence.isEmpty() && extractor.extract(OcrResult(text, emptyList(), 0)).isNotEmpty()) return null
        return SuspiciousScreenshotRegion(text, bounds,
            (if (noisyEvidence.isNotEmpty()) 100 else 50) + if (elementPriority) 10 else 0)
    }
}

/** Coordinates are in the upright, decoded Bitmap used for pass 1, never the original file size. */
internal data class ScreenshotRoiCrop(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val outputWidth: Int,
    val outputHeight: Int,
)

internal object ScreenshotRoiCropPlanner {
    private const val MAX_OUTPUT_SIDE = 1_200
    private const val MAX_OUTPUT_PIXELS = 1_000_000L

    fun plan(bounds: OcrBounds, imageWidth: Int, imageHeight: Int): ScreenshotRoiCrop? {
        if (imageWidth <= 0 || imageHeight <= 0 || bounds.width <= 0 || bounds.height <= 0) return null
        val padX = ceil(bounds.width * 0.15).toInt().coerceAtLeast(1)
        val padY = ceil(bounds.height * 0.25).toInt().coerceAtLeast(1)
        val left = (bounds.left - padX).coerceIn(0, imageWidth)
        val top = (bounds.top - padY).coerceIn(0, imageHeight)
        val right = (bounds.right + padX).coerceIn(0, imageWidth)
        val bottom = (bounds.bottom + padY).coerceIn(0, imageHeight)
        val width = right - left
        val height = bottom - top
        if (width <= 0 || height <= 0) return null
        val desiredScale = if (maxOf(width, height) < 160) 3.0 else 2.0
        val scale = min(desiredScale, min(MAX_OUTPUT_SIDE.toDouble() / maxOf(width, height),
            sqrt(MAX_OUTPUT_PIXELS.toDouble() / (width.toLong() * height))))
        return ScreenshotRoiCrop(left, top, width, height,
            (width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
    }
}
