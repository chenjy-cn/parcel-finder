package com.example.parcelfinder.ui.photo

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.parcelfinder.BuildConfig
import com.example.parcelfinder.R
import com.example.parcelfinder.domain.pickup.CandidateDiagnostic
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.PickupCodeExtractor
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ui.ImportedTargetsResult
import com.example.parcelfinder.ui.ScreenshotEntryMode
import com.example.parcelfinder.ui.SharedImageBatchRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private sealed interface ScreenshotUiState {
    data object Empty : ScreenshotUiState
    data object Loading : ScreenshotUiState
    data class Processing(val index: Int, val total: Int) : ScreenshotUiState
    data class Review(
        val candidates: List<PickupCodeCandidate>,
        val importCandidates: List<PickupCodeCandidate>,
        val selected: Set<String>,
        val latinDiagnostics: OcrResult? = null,
        val chineseDiagnostics: OcrResult? = null,
        val candidateDiagnostics: List<CandidateDiagnostic> = emptyList(),
        val recoveryTrace: List<String> = emptyList(),
        val candidateSources: Map<String, String> = emptyMap(),
        val performance: ScreenshotImportPerformance? = null,
        val batch: ImageBatchOutcome<ImageImportResult>? = null,
        val importResult: ImportedTargetsResult? = null,
    ) : ScreenshotUiState
    data class Failure(val messageRes: Int) : ScreenshotUiState
}

private data class ImageImportResult(
    val candidates: List<PickupCodeCandidate>,
    val candidateSources: Map<String, String>,
    val singleImageDiagnostics: ScreenshotRecoveryOutput?,
)

/** Screenshot OCR and bounded ROI recovery remain in memory; only confirmed targets enter SavedState. */
@Composable
fun PhotoSearchScreen(
    latinOcrEngineFactory: () -> OcrEngine,
    chineseOcrEngineFactory: () -> OcrEngine,
    entryMode: ScreenshotEntryMode,
    sharedImageRequest: SharedImageBatchRequest?,
    onSharedImageRequestConsumed: (Long) -> Unit,
    onScreenshotPickerChosen: () -> Unit,
    onAddCandidates: (List<PickupCodeCandidate>) -> ImportedTargetsResult,
    onStartCameraSearch: () -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val loader = remember(context) { PhotoBitmapLoader(context.contentResolver) }
    val extractor = remember { PickupCodeExtractor() }
    val requestGate = remember { PhotoSearchRequestGate() }
    val activeRecovery = remember { mutableStateOf<ScreenshotImportRecovery?>(null) }
    val activeBatchJob = remember { mutableStateOf<Job?>(null) }
    var state by remember { mutableStateOf<ScreenshotUiState>(ScreenshotUiState.Empty) }
    var requestId by remember { mutableLongStateOf(0L) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var showCandidateDiagnostics by remember { mutableStateOf(false) }
    var showRecoveryDiagnostics by remember { mutableStateOf(false) }
    var pendingPickerRequestId by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(requestGate) {
        onDispose {
            requestGate.invalidate()
            activeBatchJob.value?.cancel()
            activeRecovery.value?.cancel()
        }
    }

    fun beginImageRequest(): Long {
        activeBatchJob.value?.cancel()
        activeBatchJob.value = null
        activeRecovery.value?.cancel()
        activeRecovery.value = null
        requestId = requestGate.begin()
        state = ScreenshotUiState.Empty // A late result cannot repopulate the previous review.
        showDiagnostics = false
        showCandidateDiagnostics = false
        showRecoveryDiagnostics = false
        return requestId
    }

    /** Picker and Share differ only in Uri source; both use this serial batch pipeline. */
    fun processImages(uris: List<Uri>, selectedRequest: Long, shared: Boolean) {
        if (!requestGate.isCurrent(selectedRequest)) return
        state = ScreenshotUiState.Loading
        activeBatchJob.value = scope.launch {
            val result = SequentialImageBatch<Uri, ImageImportResult>(SystemClock::elapsedRealtime).run(
                images = uris,
                onStart = { index, total ->
                    if (requestGate.isCurrent(selectedRequest)) state = ScreenshotUiState.Processing(index, total)
                },
                process = { uri ->
                    val bitmap = withContext(Dispatchers.IO) { loader.load(uri) }
                    if (!requestGate.isCurrent(selectedRequest)) {
                        bitmap.recycle()
                        throw kotlinx.coroutines.CancellationException("Superseded screenshot batch")
                    }
                    val latinEngine = try { latinOcrEngineFactory() }
                        catch (error: Exception) { FailedScreenshotOcrEngine(error) }
                    val chineseEngine = try { chineseOcrEngineFactory() }
                        catch (error: Exception) { FailedScreenshotOcrEngine(error) }
                    val output = suspendCancellableCoroutine<Result<ScreenshotRecoveryOutput>> { continuation ->
                        val recovery = ScreenshotImportRecovery(latinEngine, chineseEngine, extractor,
                            mainExecutor, BuildConfig.DEBUG) { recoveryResult ->
                            if (continuation.isActive) continuation.resume(recoveryResult)
                        }
                        activeRecovery.value = recovery
                        continuation.invokeOnCancellation { recovery.cancel() }
                        try { recovery.start(bitmap) } catch (error: Throwable) {
                            recovery.cancel()
                            if (continuation.isActive) continuation.resume(Result.failure(error))
                        }
                    }.getOrThrow()
                    activeRecovery.value = null
                    ImageImportResult(
                        candidates = output.candidates,
                        candidateSources = output.candidateSources,
                        singleImageDiagnostics = if (uris.size == 1) output else null,
                    )
                },
            )
            if (!requestGate.isCurrent(selectedRequest)) return@launch
            if (result.successes.isEmpty()) {
                state = ScreenshotUiState.Failure(
                    if (shared && uris.size > 1) R.string.photo_shared_images_error
                    else if (shared) R.string.photo_shared_image_error
                    else R.string.photo_image_error,
                )
                return@launch
            }
            val candidateGroups = result.successes.map { it.second.candidates }
            val candidates = mergeBatchCandidates(candidateGroups)
            // Keep same-confidence per-image Shelf evidence for Add, without altering the
            // Phase 11B global Candidate Merge or presenting duplicate Camera Targets.
            val importCandidates = batchImportEvidence(candidateGroups, candidates)
            val single = result.successes.singleOrNull()?.second?.singleImageDiagnostics
            val sources = if (BuildConfig.DEBUG) buildMap {
                result.successes.forEach { (index, image) ->
                    image.candidates.forEach { candidate ->
                        val source = image.candidateSources[candidate.targetCode].orEmpty()
                        val label = if (uris.size > 1) "Image $index · $source" else source
                        put(candidate.targetCode, listOfNotNull(get(candidate.targetCode), label)
                            .filter(String::isNotBlank).distinct().joinToString("; "))
                    }
                }
            } else emptyMap()
            state = ScreenshotUiState.Review(
                candidates = candidates,
                importCandidates = importCandidates,
                selected = candidates.filter { it.confidence == ExtractionConfidence.HIGH }
                    .map { it.targetCode }.toSet(),
                latinDiagnostics = single?.latinOcr,
                chineseDiagnostics = single?.chineseOcr,
                candidateDiagnostics = single?.diagnostics.orEmpty(),
                recoveryTrace = single?.recoveryTrace.orEmpty(),
                candidateSources = sources,
                performance = single?.performance,
                batch = if (shared) result else null,
            )
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        val selectedRequest = pendingPickerRequestId ?: return@rememberLauncherForActivityResult
        pendingPickerRequestId = null
        if (!requestGate.isCurrent(selectedRequest)) return@rememberLauncherForActivityResult
        if (uri == null) state = ScreenshotUiState.Empty
        else processImages(listOf(uri), selectedRequest, shared = false)
    }

    fun selectScreenshot(fromUserAction: Boolean = false) {
        if (fromUserAction) onScreenshotPickerChosen()
        pendingPickerRequestId = beginImageRequest()
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LaunchedEffect(Unit) {
        if (entryMode == ScreenshotEntryMode.PICKER) selectScreenshot()
        else if (sharedImageRequest == null) state = ScreenshotUiState.Failure(R.string.photo_shared_image_error)
    }

    LaunchedEffect(sharedImageRequest?.id) {
        val request = sharedImageRequest ?: return@LaunchedEffect
        onSharedImageRequestConsumed(request.id)
        pendingPickerRequestId = null
        val selectedRequest = beginImageRequest()
        val uris = try { request.uriStrings.map(Uri::parse) } catch (_: RuntimeException) { emptyList() }
        when {
            request.tooMany -> state = ScreenshotUiState.Failure(R.string.photo_too_many_images)
            uris.isEmpty() -> state = ScreenshotUiState.Failure(R.string.photo_shared_image_error)
            else -> processImages(uris, selectedRequest, shared = true)
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("photo_back")) {
                Text(stringResource(R.string.back))
            }
            Text(stringResource(R.string.photo_title), style = MaterialTheme.typography.titleLarge)
        }
        when (val current = state) {
            ScreenshotUiState.Empty -> Text(stringResource(R.string.photo_choose_prompt), modifier = Modifier.testTag("photo_status"))
            ScreenshotUiState.Loading -> Text(stringResource(R.string.photo_loading), modifier = Modifier.testTag("photo_status"))
            is ScreenshotUiState.Processing -> Text(
                if (current.total > 1) stringResource(R.string.photo_processing_images, current.index, current.total)
                else stringResource(R.string.photo_recognizing), modifier = Modifier.testTag("photo_status"))
            is ScreenshotUiState.Failure -> Text(stringResource(current.messageRes), modifier = Modifier.testTag("photo_status"))
            is ScreenshotUiState.Review -> {
                current.batch?.takeIf { it.failedCount > 0 || it.successes.size > 1 }?.let { batch ->
                    Text(stringResource(R.string.photo_batch_success, batch.successes.size,
                        batch.successes.size + batch.failedCount))
                }
                if (BuildConfig.DEBUG) current.batch?.let { batch ->
                    Text("Batch: ${batch.successes.size + batch.failedCount} images · ${batch.totalMs} ms · " +
                        "success ${batch.successes.size} · failed ${batch.failedCount} · " +
                        "per-image ${batch.perImageMs.joinToString(",")} ms",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    if (current.candidates.isEmpty()) stringResource(R.string.photo_no_codes)
                    else stringResource(R.string.photo_found_codes, current.candidates.size),
                    modifier = Modifier.testTag("photo_status"),
                )
                if (BuildConfig.DEBUG && (current.latinDiagnostics != null || current.chineseDiagnostics != null)) {
                    TextButton(
                        onClick = { showDiagnostics = !showDiagnostics },
                        modifier = Modifier.testTag("screenshot_ocr_diagnostics_toggle"),
                    ) { Text(if (showDiagnostics) "Hide OCR Diagnostics" else "OCR Diagnostics · Debug only") }
                    if (showDiagnostics) {
                        Text(
                            buildString {
                                current.latinDiagnostics?.let { append("PASS A · LATIN\n").append(formatDiagnostics(it)) }
                                current.chineseDiagnostics?.let { append("\nPASS B · CHINESE\n").append(formatDiagnostics(it)) }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                                .testTag("screenshot_ocr_diagnostics"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (current.recoveryTrace.isNotEmpty()) {
                        TextButton(
                            onClick = { showRecoveryDiagnostics = !showRecoveryDiagnostics },
                            modifier = Modifier.testTag("screenshot_recovery_diagnostics_toggle"),
                        ) { Text(if (showRecoveryDiagnostics) "Hide Recovery Diagnostics" else "Recovery Diagnostics · Debug only") }
                        if (showRecoveryDiagnostics) {
                            current.performance?.let { perf ->
                                Text(
                                    "Latin OCR ${perf.latinFullOcrMs} ms · Chinese OCR ${perf.chineseFullOcrMs} ms\n" +
                                        "ROI recovery ${perf.roiRecoveryMs} ms · Total ${perf.totalMs} ms",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("screenshot_ensemble_performance"),
                                )
                            }
                            Text(
                                current.recoveryTrace.joinToString("\n\n"),
                                modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                                    .verticalScroll(rememberScrollState())
                                    .testTag("screenshot_recovery_diagnostics"),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    TextButton(
                        onClick = { showCandidateDiagnostics = !showCandidateDiagnostics },
                        modifier = Modifier.testTag("screenshot_candidate_diagnostics_toggle"),
                    ) { Text(if (showCandidateDiagnostics) "Hide Candidate Diagnostics" else "Candidate Diagnostics · Debug only") }
                    if (showCandidateDiagnostics) {
                        Text(
                            formatCandidateDiagnostics(current.candidateDiagnostics),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                                .testTag("screenshot_candidate_diagnostics"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (current.candidates.isNotEmpty()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        current.candidates.forEach { candidate ->
                            Row(
                                modifier = Modifier.fillMaxWidth().testTag("candidate_${candidate.targetCode}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val selectDescription = if (candidate.shelfHint.isBlank()) {
                                    stringResource(R.string.photo_select_candidate, candidate.targetCode)
                                } else {
                                    stringResource(R.string.photo_select_candidate_shelf,
                                        candidate.targetCode, candidate.shelfHint)
                                }
                                Checkbox(
                                    checked = candidate.targetCode in current.selected,
                                    enabled = current.importResult == null,
                                    modifier = Modifier.semantics { contentDescription = selectDescription },
                                    onCheckedChange = { checked ->
                                        state = current.copy(selected = if (checked) {
                                            current.selected + candidate.targetCode
                                        } else {
                                            current.selected - candidate.targetCode
                                        })
                                    },
                                )
                                Column {
                                    Text(candidate.targetCode, style = MaterialTheme.typography.titleMedium)
                                    candidate.shelfHint.takeIf(String::isNotBlank)?.let { shelf ->
                                        Text(stringResource(R.string.photo_shelf_detail, shelf, candidate.fullCode),
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (BuildConfig.DEBUG) current.candidateSources[candidate.targetCode]?.let { source ->
                                        Text("OCR: $source", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (candidate.confidence == ExtractionConfidence.POSSIBLE) {
                                        Text(stringResource(R.string.photo_possible_code), style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (current.importCandidates.filter { it.targetCode == candidate.targetCode }
                                            .map { it.shelfHint }.distinct().size > 1) {
                                        Text(stringResource(R.string.photo_shelf_conflict), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    if (current.importResult == null) {
                        Button(
                            onClick = {
                                val selected = current.importCandidates.filter { it.targetCode in current.selected }
                                state = current.copy(importResult = onAddCandidates(selected))
                            },
                            enabled = current.selected.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().testTag("add_imported_targets"),
                        ) { Text(stringResource(R.string.photo_add_targets)) }
                    } else {
                        val result = current.importResult
                        Text(stringResource(R.string.photo_import_result, result.added, result.enriched,
                            result.shelfConflicts, result.duplicates, result.limitReached))
                        Button(
                            onClick = { onStartCameraSearch() },
                            modifier = Modifier.fillMaxWidth().testTag("start_camera_after_import"),
                        ) { Text(stringResource(R.string.photo_start_camera)) }
                    }
                }
            }
        }
        if (state !is ScreenshotUiState.Review || (state as ScreenshotUiState.Review).candidates.isEmpty()) {
            Spacer(Modifier.weight(1f))
        }
        Button(
            onClick = { selectScreenshot(fromUserAction = true) },
            modifier = Modifier.fillMaxWidth().testTag("photo_change_photo"),
        ) { Text(stringResource(R.string.photo_choose_another)) }
    }
}

/** One recognizer failing to initialize must not suppress the other screenshot recognizer. */
private class FailedScreenshotOcrEngine(private val error: Exception) : OcrEngine {
    override fun process(input: OcrInput, callback: (Result<OcrResult>) -> Unit) {
        callback(Result.failure(error))
    }
    override fun close() = Unit
}

/** Ephemeral screen-only diagnostics; never persisted or sent to Logcat. */
private fun formatDiagnostics(result: OcrResult): String = buildString {
    if (result.blocks.isEmpty()) {
        append("No Block hierarchy; OCR text:\n")
        append(result.text)
    } else {
        result.blocks.forEachIndexed { blockIndex, block ->
            append("Block ").append(blockIndex + 1).append(": ").append(block.text).append('\n')
            block.lines.forEachIndexed { lineIndex, line ->
                append("  Line ").append(lineIndex + 1).append(": ").append(line.text).append('\n')
                line.elements.forEachIndexed { elementIndex, element ->
                    append("    Element ").append(elementIndex + 1).append(": ")
                        .append(element.text).append(' ').append(element.boundingBox).append('\n')
                }
            }
        }
    }
}

/** Screen-only, Debug-only decisions; no Logcat, disk, or SavedState writes. */
private fun formatCandidateDiagnostics(decisions: List<CandidateDiagnostic>): String = buildString {
    if (decisions.isEmpty()) append("No candidate structures found")
    decisions.forEach { decision ->
        decision.pass?.let { append(it).append(" · ") }
        append(decision.strategy).append(" · ").append(decision.normalizedStructure).append('\n')
        decision.matchedSubstring?.let { append("Matched substring: ").append(it).append('\n') }
        decision.formatFamily?.let { append("Format family: ").append(it).append('\n') }
        decision.shelfHint?.let { append("Shelf: ").append(it).append('\n') }
        append(if (decision.accepted) "Accepted" else "Rejected")
        decision.confidence?.let { append(" · ").append(it) }
        decision.targetCode?.let { append(" · Target: ").append(it) }
        append(" · ").append(decision.reason).append("\n\n")
    }
}
