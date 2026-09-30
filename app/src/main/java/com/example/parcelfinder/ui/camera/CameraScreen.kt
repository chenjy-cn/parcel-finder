package com.example.parcelfinder.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.view.TransformExperimental
import androidx.camera.view.PreviewView
import androidx.camera.view.transform.CoordinateTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.example.parcelfinder.R
import com.example.parcelfinder.camera.CameraController
import com.example.parcelfinder.camera.CameraStatus
import com.example.parcelfinder.camera.AnalysisResolutionInfo
import com.example.parcelfinder.camera.AdaptiveResolutionDebugInfo
import com.example.parcelfinder.camera.AnalysisResolutionMode
import com.example.parcelfinder.camera.BenchmarkSegmentSummary
import com.example.parcelfinder.camera.BenchmarkScenario
import com.example.parcelfinder.camera.BenchmarkRuntimeInfo
import com.example.parcelfinder.camera.BenchmarkTestType
import com.example.parcelfinder.camera.BenchmarkHistoryEntry
import com.example.parcelfinder.camera.BenchmarkResultHistory
import com.example.parcelfinder.camera.AndroidBenchmarkHistoryStorage
import com.example.parcelfinder.camera.denseShelfSpec
import com.example.parcelfinder.camera.DetectionSample
import com.example.parcelfinder.camera.FrameAnalyzer
import com.example.parcelfinder.camera.FrameMetadata
import com.example.parcelfinder.camera.OcrBenchmarkRecorder
import com.example.parcelfinder.domain.feedback.FoundFeedbackState
import com.example.parcelfinder.domain.pickup.PickupCodeMatcher
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.domain.pickup.SearchTargetList
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ui.targetDisplayText
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
@OptIn(markerClass = [TransformExperimental::class])
fun CameraScreen(
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
    ocrEngineFactory: () -> OcrEngine,
    permissionRequestAlreadyMade: Boolean,
    onPermissionRequestStarted: () -> Unit,
    onFrameMatches: (Set<String>, Long) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val activity = context.findActivity()
    var hasCameraPermission by remember {
        mutableStateOf(context.hasCameraPermission())
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    fun requestCameraPermission() {
        onPermissionRequestStarted()
        permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(activity) {
        val lifecycleOwner = activity as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = context.hasCameraPermission()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    LaunchedEffect(hasCameraPermission, permissionRequestAlreadyMade) {
        if (!hasCameraPermission && !permissionRequestAlreadyMade) {
            requestCameraPermission()
        }
    }

    if (hasCameraPermission) {
        CameraPreviewContent(
            targets = targets,
            targetStates = targetStates,
            ocrEngineFactory = ocrEngineFactory,
            onFrameMatches = onFrameMatches,
            onBack = onBack,
            modifier = modifier,
        )
    } else {
        CameraPermissionContent(
            pickupCode = targets.firstOrNull()?.code ?: "",
            showRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(
                    it,
                    Manifest.permission.CAMERA,
                )
            } == true,
            permissionRequestAlreadyMade = permissionRequestAlreadyMade,
            onRequestPermission = ::requestCameraPermission,
            onOpenSettings = { context.openAppSettings() },
            onBack = onBack,
            modifier = modifier,
        )
    }
}

@Composable
@OptIn(markerClass = [TransformExperimental::class])
private fun CameraPreviewContent(
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
    ocrEngineFactory: () -> OcrEngine,
    onFrameMatches: (Set<String>, Long) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = context.findActivity() as LifecycleOwner
    val foundHapticFeedback = remember(context) { FoundHapticFeedback(context) }
    val currentOnFrameMatches by rememberUpdatedState(onFrameMatches)
    val cameraController = remember { CameraController(context) }
    val ocrEngine = remember { ocrEngineFactory() }
    val pickupCodeMatcher = remember { PickupCodeMatcher() }
    val boundingBoxCoordinateMapper = remember { BoundingBoxCoordinateMapper() }
    val targetBoxTracker = remember { TargetBoxTracker(BOX_HOLD_DURATION_MILLIS) }
    val currentTargets by rememberUpdatedState(targets)
    val showSmoothingToggle = remember(context) {
        ENABLE_SMOOTHING_AB_CONTROL &&
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    var smoothingEnabled by remember { mutableStateOf(true) }
    val benchmarkRecorder = remember { OcrBenchmarkRecorder() }
    val showBenchmarkControls = remember(context) {
        benchmarkToolsVisible(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
    }
    val resultHistory = remember(context, showBenchmarkControls) {
        if (showBenchmarkControls) BenchmarkResultHistory(AndroidBenchmarkHistoryStorage(context)) else null
    }
    val showDebugDetails = remember(context) {
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    var benchmarkActive by remember { mutableStateOf(false) }
    var benchmarkSummary by remember { mutableStateOf<BenchmarkSegmentSummary?>(null) }
    var debugDetailsExpanded by remember { mutableStateOf(false) }
    var historyExpanded by remember { mutableStateOf(false) }
    var historyEntries by remember(resultHistory) { mutableStateOf(resultHistory?.recent().orEmpty()) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var cameraStatus by remember { mutableStateOf<CameraStatus>(CameraStatus.Initializing) }
    var latestFrame by remember { mutableStateOf<FrameMetadata?>(null) }
    var analysisResolutionInfo by remember { mutableStateOf<AnalysisResolutionInfo?>(null) }
    var adaptiveResolutionInfo by remember { mutableStateOf<AdaptiveResolutionDebugInfo?>(null) }
    var latestOcrText by remember { mutableStateOf<String?>(null) }
    var latestOcrProcessingTimeMs by remember { mutableStateOf<Long?>(null) }
    var ocrProcessedCount by remember { mutableLongStateOf(0L) }
    var ocrErrorMessage by remember { mutableStateOf<String?>(null) }
    var matchedOcrText by remember { mutableStateOf<String?>(null) }
    var latestMatchingTimeNanos by remember { mutableStateOf<Long?>(null) }
    var visibleBoxes by remember { mutableStateOf<List<TargetBoxTracker.VisibleBox>>(emptyList()) }
    var lastCoordinateLogMillis by remember { mutableLongStateOf(0L) }
    val frameAnalyzer = remember {
        FrameAnalyzer(
            ocrEngine = ocrEngine,
            resultExecutor = ContextCompat.getMainExecutor(context),
            onFrameObserved = { metadata -> latestFrame = metadata },
            onOcrResult = { frameResult ->
                val result = frameResult.ocrResult
                cameraController.recordOcrProcessingTime(result.processingTimeMs)
                ocrProcessedCount += 1
                latestOcrProcessingTimeMs = result.processingTimeMs
                val debugText = result.toDebugText()
                debugText?.let { latestOcrText = it }
                val matchResult = pickupCodeMatcher.matchAll(currentTargets.map { it.code }, result)
                val matchFinishedNanos = SystemClock.elapsedRealtimeNanos()
                var mappingFinishedNanos = matchFinishedNanos
                var boxPublishedNanos: Long? = null
                latestMatchingTimeNanos = matchResult.matchingProcessingTimeNanos
                val now = SystemClock.elapsedRealtime()
                val matchedIds = matchResult.matches.mapTo(mutableSetOf()) { it.targetCode }
                if (currentOnFrameMatches(matchedIds, now) &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) foundHapticFeedback.pulse()
                // Debug 只显示 Matcher 选中的 OCR Element，不使用整段 OCR 文本推断目标框。
                matchedOcrText = matchResult.matches.firstOrNull()?.matchedText
                val view = previewView
                val targetTransform = view?.outputTransform
                if (view != null && targetTransform != null) {
                    matchResult.matches.forEach { match ->
                        val sourceBoundingBox = match.boundingBox ?: return@forEach
                        val mappingResult = boundingBoxCoordinateMapper.mapRectToPreview(
                            sourceBoundingBox = sourceBoundingBox,
                            sourceTransform = frameResult.sourceTransform,
                            previewTransform = targetTransform,
                            previewWidth = view.width,
                            previewHeight = view.height,
                        )
                        mappingFinishedNanos = SystemClock.elapsedRealtimeNanos()
                        if (showDebugDetails) {
                            val frame = frameResult.coordinates
                            val logicalWidth = if (frame.rotationDegrees % 180 == 0) frame.width else frame.height
                            val logicalHeight = if (frame.rotationDegrees % 180 == 0) frame.height else frame.width
                            val coordinateDebugInfo = CoordinateDebugInfo(
                                frameSequence = frameResult.timing.sequence,
                                generation = frame.generation,
                                imageSize = "${frame.width}×${frame.height}",
                                rotationDegrees = frame.rotationDegrees,
                                proxyCropRect = frame.proxyCropRect.toShortString(),
                                mediaImageCropRect = frame.mediaImageCropRect.toShortString(),
                                logicalSize = "${logicalWidth}×${logicalHeight}",
                                rawRect = sourceBoundingBox.toShortString(),
                                mappedRect = mappingResult.boundingBox?.toCoordinateString() ?: "unavailable",
                                previewSize = "${view.width}×${view.height}",
                                previewScaleType = view.scaleType.toString(),
                                outputTransformReady = true,
                                viewPortAspect = view.viewPort?.aspectRatio.toString(),
                            )
                            if (now - lastCoordinateLogMillis >= COORDINATE_LOG_INTERVAL_MILLIS) {
                                lastCoordinateLogMillis = now
                                val finalMatrix = Matrix().also { matrix ->
                                    CoordinateTransform(frameResult.sourceTransform, targetTransform)
                                        .transform(matrix)
                                }
                                Log.d(
                                    COORDINATE_LOG_TAG,
                                    "${coordinateDebugInfo} finalMatrix=$finalMatrix",
                                )
                            }
                        }
                        mappingResult.boundingBox?.let { box ->
                            targetBoxTracker.update(
                                targetId = match.targetCode,
                                raw = box,
                                nowMs = now,
                                frameReceivedNanos = frameResult.timing.frameReceivedElapsedNanos,
                                smoothingEnabled = smoothingEnabled,
                            )
                            boxPublishedNanos = SystemClock.elapsedRealtimeNanos()
                        }
                    }
                }
                targetBoxTracker.expire(now)
                visibleBoxes = targetBoxTracker.visibleBoxes()
                if (showBenchmarkControls) {
                    benchmarkRecorder.record(
                        DetectionSample(
                            frameSequence = frameResult.timing.sequence,
                            cameraTimestampNanos = frameResult.timing.cameraTimestampNanos,
                            frameReceivedElapsedNanos = frameResult.timing.frameReceivedElapsedNanos,
                            ocrStartedElapsedNanos = frameResult.timing.ocrStartedElapsedNanos,
                            ocrFinishedElapsedNanos = frameResult.timing.ocrFinishedElapsedNanos,
                            ocrProcessingTimeMs = result.processingTimeMs,
                            matchFinishedElapsedNanos = matchFinishedNanos,
                            mappingFinishedElapsedNanos = mappingFinishedNanos,
                            boxPublishedElapsedNanos = boxPublishedNanos,
                            isMatch = matchResult.matches.isNotEmpty(),
                            matchingProcessingTimeNanos = matchResult.matchingProcessingTimeNanos,
                            matchedTargetIndices = currentTargets.mapIndexedNotNull { index, target ->
                                index.takeIf { target.code in matchedIds }
                            }.toSet(),
                        ),
                    )
                }
                ocrErrorMessage = null
            },
            onOcrError = { exception ->
                ocrErrorMessage = exception.message ?: "Unknown OCR error"
            },
        )
    }

    LaunchedEffect(frameAnalyzer, benchmarkRecorder, showBenchmarkControls) {
        if (!showBenchmarkControls) return@LaunchedEffect
        while (true) {
            delay(BENCHMARK_UI_REFRESH_INTERVAL_MILLIS)
            val counters = frameAnalyzer.countersSnapshot()
            benchmarkSummary = benchmarkRecorder.snapshot(counters) ?: benchmarkSummary
            benchmarkRecorder.reportIfDue(counters)
        }
    }

    DisposableEffect(benchmarkRecorder, frameAnalyzer, resultHistory) {
        onDispose {
            benchmarkRecorder.stop(frameAnalyzer.countersSnapshot())?.let { stopped ->
                resultHistory?.append(stopped, System.currentTimeMillis())
            }
        }
    }

    DisposableEffect(lifecycleOwner, targetBoxTracker) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                targetBoxTracker.reset()
                visibleBoxes = emptyList()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            targetBoxTracker.reset()
        }
    }

    LaunchedEffect(visibleBoxes, showBenchmarkControls) {
        if (!showBenchmarkControls) return@LaunchedEffect
        val frameReceived = visibleBoxes.firstOrNull()?.frameReceivedNanos ?: return@LaunchedEffect
        while (visibleBoxes.isNotEmpty()) {
            benchmarkRecorder.recordVisibleBoxAge(
                frameReceivedElapsedNanos = frameReceived,
                nowNanos = SystemClock.elapsedRealtimeNanos(),
            )
            delay(BOX_AGE_SAMPLING_INTERVAL_MILLIS)
        }
    }

    LaunchedEffect(visibleBoxes.isNotEmpty()) {
        while (visibleBoxes.isNotEmpty()) {
            delay(50L)
            targetBoxTracker.expire(SystemClock.elapsedRealtime())
            val current = targetBoxTracker.visibleBoxes()
            if (current != visibleBoxes) visibleBoxes = current
        }
    }

    DisposableEffect(previewView, lifecycleOwner) {
        val view = previewView
        if (view != null) {
            val streamObserver = Observer<PreviewView.StreamState> { streamState ->
                if (streamState == PreviewView.StreamState.STREAMING) {
                    cameraStatus = CameraStatus.Streaming
                } else if (cameraStatus == CameraStatus.Streaming) {
                    cameraStatus = CameraStatus.Bound
                }
            }
            view.previewStreamState.observe(lifecycleOwner, streamObserver)
            view.doOnLayout {
                targetBoxTracker.reset()
                visibleBoxes = emptyList()
                cameraController.bind(
                    lifecycleOwner = lifecycleOwner,
                    previewView = view,
                    analyzer = frameAnalyzer,
                    onStatusChanged = { cameraStatus = it },
                    onAnalysisResolution = { analysisResolutionInfo = it },
                    onAdaptiveInfo = {
                        adaptiveResolutionInfo = it
                        benchmarkRecorder.updateRuntime(it.toBenchmarkRuntime())
                    },
                    onResolutionChanging = {
                        targetBoxTracker.reset()
                        visibleBoxes = emptyList()
                        matchedOcrText = null
                        latestFrame = null
                        latestOcrText = null
                    },
                )
            }
            onDispose {
                view.previewStreamState.removeObserver(streamObserver)
                targetBoxTracker.reset()
                cameraController.unbind()
            }
        } else {
            onDispose {
                targetBoxTracker.reset()
                cameraController.unbind()
            }
        }
    }

    DisposableEffect(cameraController, ocrEngine) {
        onDispose {
            cameraController.close()
            ocrEngine.close()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val activity = context.findActivity()
        val window = activity?.window
        val insetsController = window?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        val previousLightStatusBars = insetsController?.isAppearanceLightStatusBars
        insetsController?.isAppearanceLightStatusBars = false

        onDispose {
            if (previousLightStatusBars != null) {
                insetsController?.isAppearanceLightStatusBars = previousLightStatusBars
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { viewContext ->
                PreviewView(viewContext).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewView = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_preview"),
        )

        if (visibleBoxes.isNotEmpty()) {
            MultiTargetBoundingBoxOverlay(boxes = visibleBoxes.map { it.box })
        }
        CameraTopOverlay(
            targets = targets,
            targetStates = targetStates,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        if (showSmoothingToggle) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 80.dp, end = 12.dp),
            ) {
                TextButton(
                    onClick = {
                        targetBoxTracker.reset()
                        smoothingEnabled = !smoothingEnabled
                        visibleBoxes = emptyList()
                    },
                    modifier = Modifier.testTag("smoothing_toggle"),
                ) {
                    Text("Box Smoothing: ${if (smoothingEnabled) "ON" else "OFF"}")
                }
            }
        }
        if (showBenchmarkControls) {
            BenchmarkControls(
                active = benchmarkActive,
                summary = benchmarkSummary,
                targetCount = targets.size,
                resolutionInfo = adaptiveResolutionInfo,
                detailsExpanded = debugDetailsExpanded,
                resultsExpanded = historyExpanded,
                onToggleDetails = {
                    debugDetailsExpanded = !debugDetailsExpanded
                    if (debugDetailsExpanded) historyExpanded = false
                },
                onToggleResults = {
                    historyExpanded = !historyExpanded
                    if (historyExpanded) {
                        debugDetailsExpanded = false
                        historyEntries = resultHistory?.recent().orEmpty()
                    }
                },
                onSelectResolution = cameraController::setResolutionMode,
                onStart = { scenario, type ->
                    benchmarkSummary = benchmarkRecorder.start(
                        type = type,
                        counters = frameAnalyzer.countersSnapshot(),
                        scenario = scenario,
                        targetCount = targets.size,
                        runtime = adaptiveResolutionInfo.toBenchmarkRuntime(),
                    )
                    benchmarkActive = true
                },
                onStop = {
                    benchmarkRecorder.updateRuntime(adaptiveResolutionInfo.toBenchmarkRuntime())
                    val stopped = benchmarkRecorder.stop(frameAnalyzer.countersSnapshot())
                    benchmarkSummary = stopped
                    if (stopped != null) {
                        historyEntries = resultHistory?.append(stopped, System.currentTimeMillis()).orEmpty()
                    }
                    benchmarkActive = false
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 62.dp),
            )
        }
        if (showBenchmarkControls && historyExpanded) {
            BenchmarkResultHistoryPanel(
                entries = historyEntries,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (showDebugDetails && debugDetailsExpanded) {
            CameraDebugDetails(
                cameraStatus = cameraStatus,
                frameMetadata = latestFrame,
                analysisResolutionInfo = analysisResolutionInfo,
                adaptiveResolutionInfo = adaptiveResolutionInfo,
                latestOcrText = latestOcrText,
                latestOcrProcessingTimeMs = latestOcrProcessingTimeMs,
                ocrProcessedCount = ocrProcessedCount,
                ocrErrorMessage = ocrErrorMessage,
                targets = targets,
                targetStates = targetStates,
                matchedOcrText = matchedOcrText,
                latestMatchingTimeNanos = latestMatchingTimeNanos,
                benchmarkSummary = benchmarkSummary,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (cameraStatus is CameraStatus.Error || ocrErrorMessage != null) {
            Text(
                text = stringResource(R.string.camera_user_error),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Red.copy(alpha = 0.85f))
                    .padding(8.dp),
            )
        }
    }
}

@Composable
private fun BenchmarkControls(
    active: Boolean,
    summary: BenchmarkSegmentSummary?,
    targetCount: Int,
    resolutionInfo: AdaptiveResolutionDebugInfo?,
    detailsExpanded: Boolean,
    resultsExpanded: Boolean,
    onToggleDetails: () -> Unit,
    onToggleResults: () -> Unit,
    onSelectResolution: (AnalysisResolutionMode) -> Unit,
    onStart: (BenchmarkScenario, BenchmarkTestType) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedScenario by remember { mutableStateOf(BenchmarkScenario.REAL_BASELINE) }
    var selectedType by remember { mutableStateOf(BenchmarkTestType.STATIC) }
    var scenarioMenuExpanded by remember { mutableStateOf(false) }
    var resolutionMenuExpanded by remember { mutableStateOf(false) }
    val expectedTargets = selectedScenario.denseShelfSpec()?.expectedTargets ?: when (selectedScenario) {
        BenchmarkScenario.BASELINE -> 1
        else -> null
    }
    val targetCountValid = expectedTargets?.let { targetCount == it }
        ?: (targetCount in 1..SearchTargetList.MAX_TARGETS)
    val autoResolution = resolutionInfo?.mode == AnalysisResolutionMode.Auto
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.68f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("benchmark_controls"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (active) {
                Text(
                    text = "${(summary?.scenario ?: selectedScenario).compactLabel()} · " +
                        "${summary?.type ?: selectedType} · ${summary?.durationSeconds?.toInt() ?: 0}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                )
                CompactDebugButton("STOP", onStop, Modifier.testTag("benchmark_stop"))
                } else {
                Box(modifier = Modifier.testTag("adaptive_resolution_controls")) {
                    CompactDebugButton(
                        label = if (autoResolution) "AUTO ▾" else "Tier ${resolutionInfo?.tier ?: "—"} ▾",
                        onClick = { resolutionMenuExpanded = true },
                        enabled = resolutionInfo != null,
                    )
                    DropdownMenu(
                        expanded = resolutionMenuExpanded,
                        onDismissRequest = { resolutionMenuExpanded = false },
                    ) {
                        DropdownMenuItem(text = { Text("AUTO") }, onClick = {
                            resolutionMenuExpanded = false
                            onSelectResolution(AnalysisResolutionMode.Auto)
                        })
                        resolutionInfo?.candidates?.forEachIndexed { index, candidate ->
                            DropdownMenuItem(
                                text = { Text("Tier $index — ${candidate.width}×${candidate.height}") },
                                onClick = {
                                    resolutionMenuExpanded = false
                                    onSelectResolution(AnalysisResolutionMode.ForceTier(index))
                                },
                            )
                        }
                    }
                }
                Box {
                    CompactDebugButton(
                        "${selectedScenario.compactLabel()} ▾",
                        { scenarioMenuExpanded = true },
                        Modifier.testTag("benchmark_scenario_selector"),
                    )
                    DropdownMenu(
                        expanded = scenarioMenuExpanded,
                        onDismissRequest = { scenarioMenuExpanded = false },
                    ) {
                        (listOf(BenchmarkScenario.BASELINE) + BenchmarkScenario.entries.filter {
                            it.denseShelfSpec() != null || (it.name.startsWith("REAL_") && it != BenchmarkScenario.REAL_PARCEL)
                        }).forEach { scenario ->
                            DropdownMenuItem(
                                text = { Text(scenario.name) },
                                onClick = {
                                    selectedScenario = scenario
                                    scenarioMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                CompactDebugButton(
                    "${selectedType.name} ▾",
                    {
                        selectedType = if (selectedType == BenchmarkTestType.STATIC) {
                            BenchmarkTestType.MOVING
                        } else BenchmarkTestType.STATIC
                    },
                    Modifier.testTag("benchmark_type_selector"),
                )
                CompactDebugButton(
                    "START",
                    { onStart(selectedScenario, selectedType) },
                    Modifier.testTag("benchmark_start"),
                    enabled = targetCountValid && autoResolution,
                )
                }
            }
            CompactDebugButton(
                if (detailsExpanded) "Close details" else "Details",
                onToggleDetails,
                Modifier.testTag("debug_details_toggle"),
            )
            CompactDebugButton(
                if (resultsExpanded) "Close results" else "Results",
                onToggleResults,
                Modifier.testTag("benchmark_results_toggle"),
            )
        }
        Text(
            text = buildString {
                append("${(summary?.scenario ?: selectedScenario).name} · ")
                append(if (autoResolution) "AUTO" else "FORCED")
                append(" · ")
                append(resolutionInfo?.actual?.let { "${it.width}×${it.height}" } ?: "—")
                append(" · ")
                append(resolutionInfo?.state ?: "STARTING")
                if (!active && !targetCountValid) {
                    append(" · Targets $targetCount/${expectedTargets ?: "1..${SearchTargetList.MAX_TARGETS}"}")
                }
                if (!active && !autoResolution) append(" · AUTO required")
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.84f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

private fun BenchmarkScenario.compactLabel(): String = when (this) {
    BenchmarkScenario.DENSE_A_5_TARGETS -> "A5"
    BenchmarkScenario.DENSE_B_10_TARGETS -> "B10"
    BenchmarkScenario.DENSE_C_20_TARGETS -> "C20"
    BenchmarkScenario.DENSE_D_NEGATIVE -> "D−"
    BenchmarkScenario.REAL_BASELINE -> "R1"
    BenchmarkScenario.REAL_DISTANCE -> "R2"
    BenchmarkScenario.REAL_ANGLE -> "R3"
    BenchmarkScenario.REAL_GLARE -> "R4"
    BenchmarkScenario.REAL_CLUTTER -> "R5"
    BenchmarkScenario.REAL_MULTI_PARCEL -> "R6"
    BenchmarkScenario.REAL_MOVING -> "R7"
    BenchmarkScenario.REAL_PARTIAL_OCCLUSION -> "R8"
    BenchmarkScenario.REAL_NEGATIVE -> "R9"
    else -> name
}

@Composable
private fun CompactDebugButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
        modifier = modifier.heightIn(min = 32.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) Color.White else Color.LightGray,
            maxLines = 1,
        )
    }
}

@Composable
private fun CameraTopOverlay(
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val foundCount = targets.count { targetStates[it.id] == FoundFeedbackState.FOUND }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(
                text = stringResource(R.string.back),
                color = Color.White,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    targets.size == 1 && foundCount > 0 -> stringResource(R.string.target_found, targetDisplayText(targets.first()))
                    targets.size == 1 -> stringResource(R.string.searching_for)
                    compactTargetStatusStringRes(foundCount, targets.size) == R.string.camera_searching_count ->
                        stringResource(R.string.camera_searching_count, targets.size)
                    compactTargetStatusStringRes(foundCount, targets.size) == R.string.camera_all_found ->
                        stringResource(R.string.camera_all_found, targets.size, targets.size)
                    else -> stringResource(R.string.camera_found_count, foundCount, targets.size)
                },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.testTag("target_match_status"),
            )
            if (targets.size == 1 && foundCount == 0) Text(
                text = targetDisplayText(targets.first()),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.86f),
            )
            if (targets.size > 1) Row(Modifier.horizontalScroll(rememberScrollState())) {
                targets.forEach { target ->
                    Text(
                        text = "${if (targetStates[target.id] == FoundFeedbackState.FOUND) "✅" else "○"} ${targetDisplayText(target)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        modifier = Modifier.padding(end = 10.dp).testTag("target_status_${target.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraDebugDetails(
    cameraStatus: CameraStatus,
    frameMetadata: FrameMetadata?,
    analysisResolutionInfo: AnalysisResolutionInfo?,
    adaptiveResolutionInfo: AdaptiveResolutionDebugInfo?,
    latestOcrText: String?,
    latestOcrProcessingTimeMs: Long?,
    ocrProcessedCount: Long,
    ocrErrorMessage: String?,
    targets: List<SearchTarget>,
    targetStates: Map<String, FoundFeedbackState>,
    matchedOcrText: String?,
    latestMatchingTimeNanos: Long?,
    benchmarkSummary: BenchmarkSegmentSummary?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 340.dp)
            .background(Color.Black.copy(alpha = 0.88f))
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
            .testTag("debug_details_panel"),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("Debug details · ${targets.size} targets", style = MaterialTheme.typography.titleSmall, color = Color.White)
        if (targets.size > 1) targets.forEach { target ->
            Text(
                text = "${if (targetStates[target.id] == FoundFeedbackState.FOUND) "✅" else "○"} ${target.displayLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.testTag("target_state_${target.id}"),
            )
        }
        if (cameraStatus is CameraStatus.Error) {
            Text(cameraStatus.message, color = Color.Red)
        }
        if (ocrErrorMessage != null) {
            Text(ocrErrorMessage, color = Color.Red, maxLines = 2)
        }
        Text(
            text = when (cameraStatus) {
                CameraStatus.Initializing -> stringResource(R.string.camera_status_initializing)
                CameraStatus.Bound -> stringResource(R.string.camera_status_ready)
                CameraStatus.Streaming -> stringResource(R.string.camera_status_streaming)
                is CameraStatus.Error -> stringResource(R.string.camera_status_error)
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.testTag("camera_status"),
        )
        if (frameMetadata != null) {
            Text(
                text = stringResource(
                    R.string.camera_frame_metadata,
                    frameMetadata.width,
                    frameMetadata.height,
                    frameMetadata.rotationDegrees,
                    frameMetadata.sequence,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.testTag("frame_metadata"),
            )
        }
        analysisResolutionInfo?.let { resolution ->
            Text(
                text = "Requested analysis: ${resolution.requested.width} × ${resolution.requested.height}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
            val actual = resolution.selectedByCameraX
            Text(
                text = "Actual analysis: ${actual?.width ?: "—"} × ${actual?.height ?: "—"}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
        adaptiveResolutionInfo?.let { info ->
            val performance = info.performance
            Text(
                text = "Resolution: ${if (info.mode == AnalysisResolutionMode.Auto) "AUTO" else "FORCED"} " +
                    "· Tier ${info.tier + 1}/${info.candidates.size} · ${info.state}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
            Text(
                text = "OCR p50/p90: ${performance?.medianMs ?: "—"}/" +
                    "${performance?.p90Ms ?: "—"} ms · Rate: " +
                    "${performance?.let { "%.1f".format(it.ocrRate) } ?: "—"}/s",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
            Text(
                text = "Busy: ${performance?.let { "%.0f".format(it.busyRatio * 100) } ?: "—"}% " +
                    "· Frames/OCR: ${performance?.framesReceived ?: "—"}/" +
                    "${performance?.ocrProcessed ?: "—"} · Skip: ${performance?.intervalSkipped ?: "—"}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
        if (matchedOcrText != null) {
            Text(
                text = stringResource(R.string.target_recognized_content, matchedOcrText),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 2,
                modifier = Modifier.testTag("target_matched_text"),
            )
        }
        if (latestMatchingTimeNanos != null) {
            Text(
                text = stringResource(R.string.target_matching_time, latestMatchingTimeNanos.toRoundedUpMicroseconds()),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                modifier = Modifier.testTag("target_matching_time"),
            )
        }
        Text(
            text = if (ocrErrorMessage == null) {
                stringResource(R.string.ocr_status_running)
            } else {
                stringResource(R.string.ocr_status_error)
            },
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            modifier = Modifier.testTag("ocr_status"),
        )
        Text(
            text = stringResource(R.string.ocr_latest_text, latestOcrText ?: stringResource(R.string.ocr_no_text_yet)),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            maxLines = 2,
            modifier = Modifier.testTag("ocr_latest_text"),
        )
        if (latestOcrProcessingTimeMs != null) {
            Text(
                text = stringResource(R.string.ocr_processing_time, latestOcrProcessingTimeMs),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                modifier = Modifier.testTag("ocr_processing_time"),
            )
        }
        Text(
            text = stringResource(R.string.ocr_processed_count, ocrProcessedCount),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            modifier = Modifier.testTag("ocr_processed_count"),
        )
        benchmarkSummary?.let { summary ->
            val style = MaterialTheme.typography.labelSmall
            Text("Segment: ${summary.id} · ${summary.durationSeconds.toInt()} s", color = Color.White, style = style)
            Text("Targets/labels: ${summary.targetCount}/${summary.visibleLabelCount ?: "—"} · Unique ${summary.uniqueTargetsFound}", color = Color.White, style = style)
            Text("OCR: ${summary.ocrProcessed} · ${"%.1f".format(summary.actualOcrRate)}/s · p50/p90 ${summary.ocrProcessing?.median?.toInt() ?: "—"}/${summary.ocrProcessing?.p90 ?: "—"} ms", color = Color.White, style = style)
            Text("Matcher p50/p90: ${summary.matchingProcessingMicros?.median?.toInt() ?: "—"}/${summary.matchingProcessingMicros?.p90 ?: "—"} µs", color = Color.White, style = style)
            Text("Match/no-match: ${summary.matchCount}/${summary.noMatchCount} · Busy ${"%.1f".format(summary.busyRatio * 100)}%", color = Color.White, style = style)
            Text("Failures ${summary.ocrFailures} · Camera errors ${summary.cameraErrorEvents} · Visible box age ${summary.visibleBoxAge?.median?.toInt() ?: "—"} ms", color = Color.White, style = style)
        }
    }
}

@Composable
private fun BenchmarkResultHistoryPanel(
    entries: List<BenchmarkHistoryEntry>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp)
            .background(Color.Black.copy(alpha = 0.9f))
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
            .testTag("benchmark_results_panel"),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text("Recent Benchmark Results (${entries.size}/20)", color = Color.White)
        if (entries.isEmpty()) {
            Text("No completed segments yet", color = Color.White)
        }
        entries.forEach { entry ->
            val style = MaterialTheme.typography.labelSmall
            val timestamp = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(entry.timestampEpochMs))
            Text("${entry.scenario} · ${entry.type} · $timestamp", color = Color.White, style = style)
            Text("ID ${entry.segmentId} · ${entry.durationMs / 1_000}s · Targets ${entry.targetCount}" +
                " · Fixture labels ${entry.fixtureLabelCount ?: "—"}", color = Color.White, style = style)
            Text("OCR ${entry.ocrProcessed} · ${"%.1f".format(entry.ocrRate)}/s" +
                " · p50/p90 ${entry.ocrP50Ms?.toInt() ?: "—"}/${entry.ocrP90Ms ?: "—"} ms",
                color = Color.White, style = style)
            Text("Matcher p50/p90 ${entry.matcherP50Us?.toInt() ?: "—"}/${entry.matcherP90Us ?: "—"} µs" +
                " · Unique ${entry.uniqueTargetsFound}", color = Color.White, style = style)
            Text("Busy ${"%.1f".format(entry.busyRatio * 100)}% · Failures ${entry.ocrFailures}" +
                " · Camera errors ${entry.cameraErrors}", color = Color.White, style = style)
            Text("${entry.resolutionMode} Tier ${entry.tier?.plus(1) ?: "—"} · " +
                "${entry.analysisWidth ?: "—"}×${entry.analysisHeight ?: "—"}",
                color = Color.White, style = style)
        }
    }
}

internal fun compactTargetStatusStringRes(foundCount: Int, total: Int): Int = when {
    foundCount == 0 -> R.string.camera_searching_count
    foundCount >= total -> R.string.camera_all_found
    else -> R.string.camera_found_count
}

private data class CoordinateDebugInfo(
    val frameSequence: Long,
    val generation: Long,
    val imageSize: String,
    val rotationDegrees: Int,
    val proxyCropRect: String,
    val mediaImageCropRect: String,
    val logicalSize: String,
    val rawRect: String,
    val mappedRect: String,
    val previewSize: String,
    val previewScaleType: String,
    val outputTransformReady: Boolean,
    val viewPortAspect: String,
)

private fun PreviewBoundingBox.toCoordinateString(): String =
    "[${"%.1f".format(left)},${"%.1f".format(top)}," +
        "${"%.1f".format(right)},${"%.1f".format(bottom)}]"

private fun AdaptiveResolutionDebugInfo?.toBenchmarkRuntime(): BenchmarkRuntimeInfo =
    if (this == null) BenchmarkRuntimeInfo() else BenchmarkRuntimeInfo(
        resolutionMode = if (mode == AnalysisResolutionMode.Auto) "AUTO" else "FORCED",
        tier = tier,
        actualAnalysis = actual,
        cameraErrorEvents = cameraErrorEvents,
    )

private fun OcrResult.toDebugText(): String? = text
    .lineSequence()
    .map(String::trim)
    .filter(String::isNotEmpty)
    .take(MAX_DEBUG_TEXT_LINES)
    .joinToString(separator = " ")
    .take(MAX_DEBUG_TEXT_LENGTH)
    .ifEmpty { null }

private const val MAX_DEBUG_TEXT_LINES = 3
private const val MAX_DEBUG_TEXT_LENGTH = 120
private const val COORDINATE_LOG_TAG = "ParcelCoordinate"
private const val COORDINATE_LOG_INTERVAL_MILLIS = 1_000L
// Phase 6B 人工 A/B 已结束；默认隐藏，未来仅在明确回归时于 Debug Build 开启。
private const val ENABLE_SMOOTHING_AB_CONTROL = false
// Phase 8A 人工场景测试期间开启；仅 Debug Build 显示，Release 始终不显示。
private const val ENABLE_BENCHMARK_CONTROLS = true
internal fun benchmarkToolsVisible(debuggable: Boolean): Boolean = ENABLE_BENCHMARK_CONTROLS && debuggable
private const val BOX_HOLD_DURATION_MILLIS = 400L
private const val BENCHMARK_UI_REFRESH_INTERVAL_MILLIS = 1_000L
private const val BOX_AGE_SAMPLING_INTERVAL_MILLIS = 100L

private fun Long.toRoundedUpMicroseconds(): Long = (this + NANOSECONDS_PER_MICROSECOND - 1L) /
    NANOSECONDS_PER_MICROSECOND

private const val NANOSECONDS_PER_MICROSECOND = 1_000L

@Composable
private fun CameraPermissionContent(
    pickupCode: String,
    showRationale: Boolean,
    permissionRequestAlreadyMade: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.searching_for_code, pickupCode),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = if (permissionRequestAlreadyMade && !showRationale) {
                stringResource(R.string.camera_permission_settings_explanation)
            } else {
                stringResource(R.string.camera_permission_explanation)
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        if (!permissionRequestAlreadyMade || showRationale) {
            Button(onClick = onRequestPermission) {
                Text(stringResource(R.string.allow_camera))
            }
        } else {
            Button(onClick = onOpenSettings) {
                Text(stringResource(R.string.open_settings))
            }
        }
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.back))
        }
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
