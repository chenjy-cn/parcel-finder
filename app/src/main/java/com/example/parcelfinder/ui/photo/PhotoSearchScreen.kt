package com.example.parcelfinder.ui.photo

import android.net.Uri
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.parcelfinder.BuildConfig
import com.example.parcelfinder.domain.pickup.CandidateDiagnostic
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.PickupCodeExtractor
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrInput
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ui.ImportedTargetsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ScreenshotUiState {
    data object Empty : ScreenshotUiState
    data object Loading : ScreenshotUiState
    data object Processing : ScreenshotUiState
    data class Review(
        val candidates: List<PickupCodeCandidate>,
        val selected: Set<String>,
        val latinDiagnostics: OcrResult? = null,
        val chineseDiagnostics: OcrResult? = null,
        val candidateDiagnostics: List<CandidateDiagnostic> = emptyList(),
        val recoveryTrace: List<String> = emptyList(),
        val candidateSources: Map<String, String> = emptyMap(),
        val performance: ScreenshotImportPerformance? = null,
        val importResult: ImportedTargetsResult? = null,
    ) : ScreenshotUiState
    data class Failure(val message: String) : ScreenshotUiState
}

/** Screenshot OCR and bounded ROI recovery remain in memory; only confirmed targets enter SavedState. */
@Composable
fun PhotoSearchScreen(
    latinOcrEngineFactory: () -> OcrEngine,
    chineseOcrEngineFactory: () -> OcrEngine,
    onAddCandidates: (List<String>) -> ImportedTargetsResult,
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
    var state by remember { mutableStateOf<ScreenshotUiState>(ScreenshotUiState.Empty) }
    var requestId by remember { mutableLongStateOf(0L) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var showCandidateDiagnostics by remember { mutableStateOf(false) }
    var showRecoveryDiagnostics by remember { mutableStateOf(false) }

    DisposableEffect(requestGate) {
        onDispose {
            requestGate.invalidate()
            activeRecovery.value?.cancel()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        val selectedRequest = requestId
        if (uri == null || !requestGate.isCurrent(selectedRequest)) {
            if (requestGate.isCurrent(selectedRequest)) state = ScreenshotUiState.Empty
            return@rememberLauncherForActivityResult
        }
        state = ScreenshotUiState.Loading
        scope.launch {
            val bitmap = try {
                withContext(Dispatchers.IO) { loader.load(uri) }
            } catch (_: Exception) {
                if (requestGate.isCurrent(selectedRequest)) state = ScreenshotUiState.Failure("图片读取失败，请重新选择")
                return@launch
            }
            if (!requestGate.isCurrent(selectedRequest)) {
                bitmap.recycle()
                return@launch
            }
            state = ScreenshotUiState.Processing
            val latinEngine = try { latinOcrEngineFactory() }
                catch (error: Exception) { FailedScreenshotOcrEngine(error) }
            val chineseEngine = try { chineseOcrEngineFactory() }
                catch (error: Exception) { FailedScreenshotOcrEngine(error) }
            val recovery = ScreenshotImportRecovery(latinEngine, chineseEngine, extractor,
                mainExecutor, BuildConfig.DEBUG) { result ->
                if (!requestGate.isCurrent(selectedRequest)) return@ScreenshotImportRecovery
                activeRecovery.value = null
                state = result.fold(
                    onSuccess = { output ->
                        ScreenshotUiState.Review(
                            candidates = output.candidates,
                            selected = output.candidates.filter { it.confidence == ExtractionConfidence.HIGH }
                                .map { it.targetCode }.toSet(),
                            latinDiagnostics = output.latinOcr,
                            chineseDiagnostics = output.chineseOcr,
                            candidateDiagnostics = output.diagnostics,
                            recoveryTrace = output.recoveryTrace,
                            candidateSources = output.candidateSources,
                            performance = output.performance,
                        )
                    },
                    onFailure = { ScreenshotUiState.Failure("OCR 识别失败，请更换图片") },
                )
            }
            activeRecovery.value?.cancel()
            activeRecovery.value = recovery
            recovery.start(bitmap)
        }
    }

    fun selectScreenshot() {
        activeRecovery.value?.cancel()
        activeRecovery.value = null
        requestId = requestGate.begin()
        state = ScreenshotUiState.Empty // A late result from the previous screenshot cannot repopulate review.
        showDiagnostics = false
        showCandidateDiagnostics = false
        showRecoveryDiagnostics = false
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LaunchedEffect(Unit) { selectScreenshot() }

    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("photo_back")) { Text("Back") }
            Text("Import Screenshot", style = MaterialTheme.typography.titleLarge)
        }
        when (val current = state) {
            ScreenshotUiState.Empty -> Text("请选择短信截图", modifier = Modifier.testTag("photo_status"))
            ScreenshotUiState.Loading -> Text("正在读取截图…", modifier = Modifier.testTag("photo_status"))
            ScreenshotUiState.Processing -> Text("正在离线识别…", modifier = Modifier.testTag("photo_status"))
            is ScreenshotUiState.Failure -> Text(current.message, modifier = Modifier.testTag("photo_status"))
            is ScreenshotUiState.Review -> {
                Text(
                    if (current.candidates.isEmpty()) "No pickup codes found · 未发现符合规则的取件码"
                    else "识别到 ${current.candidates.size} 个取件码，请确认",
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
                                Checkbox(
                                    checked = candidate.targetCode in current.selected,
                                    enabled = current.importResult == null,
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
                                    Text("Shelf ${candidate.shelfHint} · ${candidate.fullCode}",
                                        style = MaterialTheme.typography.bodySmall)
                                    if (BuildConfig.DEBUG) current.candidateSources[candidate.targetCode]?.let { source ->
                                        Text("OCR: $source", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (candidate.confidence == ExtractionConfidence.POSSIBLE) {
                                        Text("Possible pickup code · 请人工确认", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    if (current.importResult == null) {
                        Button(
                            onClick = {
                                val selected = current.candidates.map { it.targetCode }
                                    .filter { it in current.selected }
                                state = current.copy(importResult = onAddCandidates(selected))
                            },
                            enabled = current.selected.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().testTag("add_imported_targets"),
                        ) { Text("Add to Targets") }
                    } else {
                        val result = current.importResult
                        Text("已添加 ${result.added} · 已存在 ${result.duplicates} · 超过 20 个上限 ${result.limitReached}")
                        Button(
                            onClick = { onStartCameraSearch() },
                            modifier = Modifier.fillMaxWidth().testTag("start_camera_after_import"),
                        ) { Text("Start Camera Search") }
                    }
                }
            }
        }
        if (state !is ScreenshotUiState.Review || (state as ScreenshotUiState.Review).candidates.isEmpty()) {
            Spacer(Modifier.weight(1f))
        }
        Button(
            onClick = ::selectScreenshot,
            modifier = Modifier.fillMaxWidth().testTag("photo_change_photo"),
        ) { Text("Choose another screenshot") }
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
