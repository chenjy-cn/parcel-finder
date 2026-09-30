package com.example.parcelfinder.ui.photo

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.core.graphics.scale
import com.example.parcelfinder.domain.pickup.CandidateDiagnostic
import com.example.parcelfinder.domain.pickup.ExtractionStrategy
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.NoisyAlphanumericRecovery
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.PickupCodeExtractor
import com.example.parcelfinder.domain.pickup.PickupCodeExtractionReport
import com.example.parcelfinder.domain.pickup.ScreenshotCandidateMerger
import com.example.parcelfinder.domain.pickup.ScreenshotRecognizerSource
import com.example.parcelfinder.domain.pickup.SourcedPickupCodeCandidate
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import java.util.concurrent.Executor

internal data class ScreenshotImportPerformance(
    val latinFullOcrMs: Long,
    val chineseFullOcrMs: Long,
    val roiRecoveryMs: Long,
    val totalMs: Long,
)

internal data class ScreenshotRecoveryOutput(
    val candidates: List<PickupCodeCandidate>,
    val latinOcr: OcrResult?,
    val chineseOcr: OcrResult?,
    val diagnostics: List<CandidateDiagnostic>,
    val recoveryTrace: List<String>,
    val candidateSources: Map<String, String>,
    val performance: ScreenshotImportPerformance?,
)

/** Screenshot-only serial Latin + Chinese ensemble; Camera retains its existing Latin engine. */
internal class ScreenshotImportRecovery(
    private val latinEngine: OcrEngine,
    private val chineseEngine: OcrEngine,
    private val extractor: PickupCodeExtractor,
    private val callbackExecutor: Executor,
    private val debug: Boolean,
    private val onFinished: (Result<ScreenshotRecoveryOutput>) -> Unit,
) {
    private var sourceBitmap: Bitmap? = null
    private var roiBitmap: Bitmap? = null
    private var inFlight = false
    private var cancelled = false
    private var finished = false
    private var startedAtMs = 0L
    private var roiStartedAtMs = 0L
    private var latinFullMs = 0L
    private var chineseFullMs = 0L
    private var firstFailure: Throwable? = null
    private var latinOcr: OcrResult? = null
    private var chineseOcr: OcrResult? = null
    private val fullResults = mutableListOf<OcrResult>()
    private val evidence = mutableListOf<SourcedPickupCodeCandidate>()
    private val fallbackEvidence = mutableListOf<SourcedPickupCodeCandidate>()
    private val diagnostics = mutableListOf<CandidateDiagnostic>()
    private val trace = mutableListOf<String>()
    private var regions: List<SuspiciousScreenshotRegion> = emptyList()
    private var nextIndex = 0

    fun start(bitmap: Bitmap) {
        check(sourceBitmap == null && !finished)
        sourceBitmap = bitmap
        startedAtMs = SystemClock.elapsedRealtime()
        runFullLatin()
    }

    /** An in-flight ML Kit task keeps its Bitmap until its callback, then closes both engines. */
    fun cancel() {
        cancelled = true
        if (!inFlight) finish(null)
    }

    private fun runFullLatin() {
        val source = sourceBitmap ?: run { finish(null); return }
        val started = SystemClock.elapsedRealtime()
        process(latinEngine, source) { result ->
            latinFullMs = SystemClock.elapsedRealtime() - started
            if (cancelled) { finish(null); return@process }
            result.fold(
                onSuccess = { ocr ->
                    if (debug) latinOcr = ocr
                    fullResults += ocr
                    collect(ocr, ScreenshotRecognizerSource.LATIN, "PASS A · LATIN")
                },
                onFailure = { firstFailure = it; if (debug) trace += "PASS A · LATIN failed" },
            )
            runFullChinese()
        }
    }

    private fun runFullChinese() {
        val source = sourceBitmap ?: run { finish(null); return }
        val started = SystemClock.elapsedRealtime()
        process(chineseEngine, source) { result ->
            chineseFullMs = SystemClock.elapsedRealtime() - started
            if (cancelled) { finish(null); return@process }
            result.fold(
                onSuccess = { ocr ->
                    if (debug) chineseOcr = ocr
                    fullResults += ocr
                    collect(ocr, ScreenshotRecognizerSource.CHINESE, "PASS B · CHINESE")
                },
                onFailure = { firstFailure = firstFailure ?: it; if (debug) trace += "PASS B · CHINESE failed" },
            )
            if (fullResults.isEmpty()) {
                finish(Result.failure(firstFailure ?: IllegalStateException("Both screenshot recognizers failed")))
            } else {
                val highTargets = ScreenshotCandidateMerger.mergeSourced(evidence)
                    .filter { it.candidate.confidence == ExtractionConfidence.HIGH }
                    .map { it.candidate.targetCode }.toSet()
                regions = ScreenshotRoiPolicy.ensembleRegions(fullResults, extractor, highTargets)
                if (regions.isNotEmpty()) roiStartedAtMs = SystemClock.elapsedRealtime()
                runNextRegion()
            }
        }
    }

    private fun runNextRegion() {
        if (cancelled) { finish(null); return }
        if (nextIndex >= regions.size) { complete(); return }
        val index = nextIndex++
        val region = regions[index]
        val source = sourceBitmap ?: run { finish(null); return }
        val crop = ScreenshotRoiCropPlanner.plan(region.bounds, source.width, source.height)
        if (crop == null) {
            addFallback(region.text)
            runNextRegion()
            return
        }
        val enlarged = try {
            val raw = Bitmap.createBitmap(source, crop.left, crop.top, crop.width, crop.height)
            if (raw.width == crop.outputWidth && raw.height == crop.outputHeight) raw
            else try {
                raw.scale(crop.outputWidth, crop.outputHeight, filter = true)
            } finally {
                if (raw !== source) raw.recycle()
            }
        } catch (_: Exception) {
            addFallback(region.text)
            runNextRegion()
            return
        } catch (_: OutOfMemoryError) {
            addFallback(region.text)
            runNextRegion()
            return
        }
        roiBitmap = enlarged
        val roiTexts = mutableListOf(region.text)
        if (debug) trace += "ROI ${index + 1}/${regions.size} · crop ${crop.width}×${crop.height} → ${crop.outputWidth}×${crop.outputHeight}"
        process(latinEngine, enlarged) { latinResult ->
            if (cancelled) { finish(null); return@process }
            latinResult.fold(
                onSuccess = { ocr ->
                    roiTexts += ocr.text
                    collect(ocr, ScreenshotRecognizerSource.ROI_LATIN, "ROI ${index + 1} · LATIN")
                },
                onFailure = { if (debug) trace += "ROI ${index + 1} · LATIN failed" },
            )
            process(chineseEngine, enlarged) { chineseResult ->
                if (roiBitmap !== sourceBitmap) roiBitmap?.recycle()
                roiBitmap = null
                if (cancelled) { finish(null); return@process }
                chineseResult.fold(
                    onSuccess = { ocr ->
                        roiTexts += ocr.text
                        collect(ocr, ScreenshotRecognizerSource.ROI_CHINESE, "ROI ${index + 1} · CHINESE")
                    },
                    onFailure = { if (debug) trace += "ROI ${index + 1} · CHINESE failed" },
                )
                // Only after both OCR attempts: noisy edge digits may yield POSSIBLE, never HIGH.
                roiTexts.forEach(::addFallback)
                runNextRegion()
            }
        }
    }

    private fun collect(ocr: OcrResult, source: ScreenshotRecognizerSource, stage: String) {
        val report = if (debug) extractor.extractDetailed(ocr)
            else PickupCodeExtractionReport(extractor.extract(ocr), emptyList())
        evidence += report.candidates.map { SourcedPickupCodeCandidate(it, source) }
        if (debug) {
            diagnostics += report.diagnostics.take((250 - diagnostics.size).coerceAtLeast(0))
                .map { it.copy(pass = stage) }
            trace += "$stage · ${report.candidates.size} candidate(s)"
        }
    }

    private fun addFallback(text: String) {
        NoisyAlphanumericRecovery.possibleIn(text).forEach { candidate ->
            fallbackEvidence += SourcedPickupCodeCandidate(candidate, ScreenshotRecognizerSource.NOISY_FALLBACK)
            if (debug && diagnostics.size < 250) diagnostics += CandidateDiagnostic(
                strategy = ExtractionStrategy.NOISY_ALPHANUMERIC_RECOVERY,
                normalizedStructure = candidate.fullCode,
                accepted = true,
                reason = "noisy edge digit; manual confirmation required",
                confidence = candidate.confidence,
                targetCode = candidate.targetCode,
                shelfHint = candidate.shelfHint,
                formatFamily = candidate.formatFamily,
                pass = "FALLBACK",
            )
        }
    }

    private fun complete() {
        val merged = ScreenshotCandidateMerger.mergeSourced(evidence + fallbackEvidence)
        val now = SystemClock.elapsedRealtime()
        finish(Result.success(ScreenshotRecoveryOutput(
            candidates = merged.map { it.candidate },
            latinOcr = if (debug) latinOcr else null,
            chineseOcr = if (debug) chineseOcr else null,
            diagnostics = if (debug) diagnostics.toList() else emptyList(),
            recoveryTrace = if (debug) trace.toList() else emptyList(),
            candidateSources = if (debug) merged.associate { it.candidate.targetCode to sourceLabel(it.sources) }
                else emptyMap(),
            performance = if (debug) ScreenshotImportPerformance(
                latinFullOcrMs = latinFullMs,
                chineseFullOcrMs = chineseFullMs,
                roiRecoveryMs = if (roiStartedAtMs == 0L) 0 else now - roiStartedAtMs,
                totalMs = now - startedAtMs,
            ) else null,
        )))
    }

    private fun sourceLabel(sources: Set<ScreenshotRecognizerSource>): String {
        val fullLatin = ScreenshotRecognizerSource.LATIN in sources
        val fullChinese = ScreenshotRecognizerSource.CHINESE in sources
        val full = if (fullLatin && fullChinese) listOf("BOTH")
            else listOfNotNull(if (fullLatin) "LATIN" else null, if (fullChinese) "CHINESE" else null)
        val roi = listOfNotNull(
            if (ScreenshotRecognizerSource.ROI_LATIN in sources) "ROI_LATIN" else null,
            if (ScreenshotRecognizerSource.ROI_CHINESE in sources) "ROI_CHINESE" else null,
            if (ScreenshotRecognizerSource.NOISY_FALLBACK in sources) "NOISY_FALLBACK" else null,
        )
        return (full + roi).joinToString(" + ")
    }

    private fun process(engine: OcrEngine, bitmap: Bitmap, callback: (Result<OcrResult>) -> Unit) {
        inFlight = true
        try {
            engine.process(OcrInput.BitmapImage(bitmap, rotationDegrees = 0)) { result ->
                callbackExecutor.execute {
                    inFlight = false
                    if (!finished) callback(result)
                }
            }
        } catch (exception: Exception) {
            inFlight = false
            callback(Result.failure(exception))
        }
    }

    private fun finish(result: Result<ScreenshotRecoveryOutput>?) {
        if (finished) return
        finished = true
        if (roiBitmap !== sourceBitmap) roiBitmap?.recycle()
        roiBitmap = null
        sourceBitmap?.recycle()
        sourceBitmap = null
        fullResults.clear()
        latinEngine.close()
        chineseEngine.close()
        if (!cancelled && result != null) onFinished(result)
    }
}
