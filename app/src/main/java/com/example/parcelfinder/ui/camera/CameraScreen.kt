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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.parcelfinder.camera.BenchmarkTestType
import com.example.parcelfinder.camera.DetectionSample
import com.example.parcelfinder.camera.FrameAnalyzer
import com.example.parcelfinder.camera.FrameMetadata
import com.example.parcelfinder.camera.OcrBenchmarkRecorder
import com.example.parcelfinder.domain.feedback.FoundFeedbackConfig
import com.example.parcelfinder.domain.pickup.PickupCodeMatchResult
import com.example.parcelfinder.domain.pickup.PickupCodeMatcher
import com.example.parcelfinder.ocr.OcrEngine
import com.example.parcelfinder.ocr.OcrResult
import kotlinx.coroutines.delay

@Composable
@OptIn(markerClass = [TransformExperimental::class])
fun CameraScreen(
    pickupCode: String,
    ocrEngineFactory: () -> OcrEngine,
    permissionRequestAlreadyMade: Boolean,
    onPermissionRequestStarted: () -> Unit,
    onTargetMatched: (Long) -> Boolean,
    onTargetNotMatched: (Long) -> Unit,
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
            pickupCode = pickupCode,
            ocrEngineFactory = ocrEngineFactory,
            onTargetMatched = onTargetMatched,
            onTargetNotMatched = onTargetNotMatched,
            onBack = onBack,
            modifier = modifier,
        )
    } else {
        CameraPermissionContent(
            pickupCode = pickupCode,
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
    pickupCode: String,
    ocrEngineFactory: () -> OcrEngine,
    onTargetMatched: (Long) -> Boolean,
    onTargetNotMatched: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = context.findActivity() as LifecycleOwner
    val foundHapticFeedback = remember(context) { FoundHapticFeedback(context) }
    val currentOnTargetMatched by rememberUpdatedState(onTargetMatched)
    val currentOnTargetNotMatched by rememberUpdatedState(onTargetNotMatched)
    val cameraController = remember { CameraController(context) }
    val ocrEngine = remember { ocrEngineFactory() }
    val pickupCodeMatcher = remember { PickupCodeMatcher() }
    val boundingBoxCoordinateMapper = remember { BoundingBoxCoordinateMapper() }
    val boundingBoxStabilizer = remember {
        BoundingBoxStabilizer(
            BoundingBoxStabilizerConfig(reacquisitionGapMs = BOX_HOLD_DURATION_MILLIS),
        )
    }
    val currentPickupCode by rememberUpdatedState(pickupCode)
    val showSmoothingToggle = remember(context) {
        ENABLE_SMOOTHING_AB_CONTROL &&
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    var smoothingEnabled by remember { mutableStateOf(true) }
    val benchmarkRecorder = remember { OcrBenchmarkRecorder() }
    val showBenchmarkControls = remember(context) {
        ENABLE_BENCHMARK_CONTROLS &&
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    val showDebugDetails = remember(context) {
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    var benchmarkActive by remember { mutableStateOf(false) }
    var benchmarkSummary by remember { mutableStateOf<BenchmarkSegmentSummary?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var cameraStatus by remember { mutableStateOf<CameraStatus>(CameraStatus.Initializing) }
    var latestFrame by remember { mutableStateOf<FrameMetadata?>(null) }
    var analysisResolutionInfo by remember { mutableStateOf<AnalysisResolutionInfo?>(null) }
    var adaptiveResolutionInfo by remember { mutableStateOf<AdaptiveResolutionDebugInfo?>(null) }
    var latestOcrText by remember { mutableStateOf<String?>(null) }
    var latestOcrProcessingTimeMs by remember { mutableStateOf<Long?>(null) }
    var ocrProcessedCount by remember { mutableLongStateOf(0L) }
    var ocrErrorMessage by remember { mutableStateOf<String?>(null) }
    var displayedMatchResult by remember { mutableStateOf<PickupCodeMatchResult?>(null) }
    var matchedOcrText by remember { mutableStateOf<String?>(null) }
    var latestMatchingTimeNanos by remember { mutableStateOf<Long?>(null) }
    var matchHoldUntilMillis by remember { mutableLongStateOf(0L) }
    var displayedBoundingBox by remember { mutableStateOf<PreviewBoundingBox?>(null) }
    var latestRawBoundingBox by remember { mutableStateOf<PreviewBoundingBox?>(null) }
    var displayedBoxFrameReceivedNanos by remember { mutableStateOf<Long?>(null) }
    var boxHoldUntilMillis by remember { mutableLongStateOf(0L) }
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
                val matchResult = pickupCodeMatcher.match(currentPickupCode, result)
                val matchFinishedNanos = SystemClock.elapsedRealtimeNanos()
                var mappingFinishedNanos = matchFinishedNanos
                var boxPublishedNanos: Long? = null
                latestMatchingTimeNanos = matchResult.matchingProcessingTimeNanos
                val now = SystemClock.elapsedRealtime()
                if (matchResult.isMatch) {
                    if (currentOnTargetMatched(now) &&
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    ) {
                        foundHapticFeedback.pulse()
                    }
                    displayedMatchResult = matchResult
                    // 这里必须显示 Matcher 真正选中的 OCR Element，不能用整段摘要冒充匹配来源。
                    matchedOcrText = matchResult.matchedText
                    matchHoldUntilMillis = now + FOUND_HOLD_DURATION_MILLIS
                    val view = previewView
                    val sourceBoundingBox = matchResult.boundingBox
                    val targetTransform = view?.outputTransform
                    if (view != null && sourceBoundingBox != null && targetTransform != null) {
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
                                matchedText = matchResult.matchedText.orEmpty(),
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
                            latestRawBoundingBox = box
                            displayedBoundingBox = if (smoothingEnabled) {
                                boundingBoxStabilizer.update(box, now, currentPickupCode)
                            } else {
                                box
                            }
                            displayedBoxFrameReceivedNanos =
                                frameResult.timing.frameReceivedElapsedNanos
                            boxHoldUntilMillis = now + BOX_HOLD_DURATION_MILLIS
                            boxPublishedNanos = SystemClock.elapsedRealtimeNanos()
                        }
                    }
                } else {
                    currentOnTargetNotMatched(now)
                    if (now >= matchHoldUntilMillis) {
                        displayedMatchResult = null
                        matchedOcrText = null
                    }
                }
                if (!matchResult.isMatch && now >= boxHoldUntilMillis) {
                    displayedBoundingBox = null
                    latestRawBoundingBox = null
                    displayedBoxFrameReceivedNanos = null
                    boundingBoxStabilizer.reset()
                }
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
                            isMatch = matchResult.isMatch,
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

    DisposableEffect(benchmarkRecorder, frameAnalyzer) {
        onDispose { benchmarkRecorder.stop(frameAnalyzer.countersSnapshot()) }
    }

    var lastSearchTarget by remember { mutableStateOf(pickupCode) }
    LaunchedEffect(pickupCode) {
        if (lastSearchTarget != pickupCode) {
            lastSearchTarget = pickupCode
            boundingBoxStabilizer.reset()
            displayedBoundingBox = null
            latestRawBoundingBox = null
            displayedBoxFrameReceivedNanos = null
            boxHoldUntilMillis = 0L
            displayedMatchResult = null
            matchedOcrText = null
            matchHoldUntilMillis = 0L
        }
    }

    DisposableEffect(lifecycleOwner, boundingBoxStabilizer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                boundingBoxStabilizer.reset()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            boundingBoxStabilizer.reset()
        }
    }

    LaunchedEffect(displayedBoxFrameReceivedNanos, displayedBoundingBox, showBenchmarkControls) {
        if (!showBenchmarkControls) return@LaunchedEffect
        val frameReceived = displayedBoxFrameReceivedNanos ?: return@LaunchedEffect
        while (displayedBoundingBox != null) {
            benchmarkRecorder.recordVisibleBoxAge(
                frameReceivedElapsedNanos = frameReceived,
                nowNanos = SystemClock.elapsedRealtimeNanos(),
            )
            delay(BOX_AGE_SAMPLING_INTERVAL_MILLIS)
        }
    }

    LaunchedEffect(boxHoldUntilMillis) {
        if (boxHoldUntilMillis <= 0L) return@LaunchedEffect
        val remainingMillis = boxHoldUntilMillis - SystemClock.elapsedRealtime()
        if (remainingMillis > 0L) delay(remainingMillis)
        if (SystemClock.elapsedRealtime() >= boxHoldUntilMillis) {
            displayedBoundingBox = null
            latestRawBoundingBox = null
            displayedBoxFrameReceivedNanos = null
            boundingBoxStabilizer.reset()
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
                boundingBoxStabilizer.reset()
                cameraController.bind(
                    lifecycleOwner = lifecycleOwner,
                    previewView = view,
                    analyzer = frameAnalyzer,
                    onStatusChanged = { cameraStatus = it },
                    onAnalysisResolution = { analysisResolutionInfo = it },
                    onAdaptiveInfo = { adaptiveResolutionInfo = it },
                    onResolutionChanging = {
                        boundingBoxStabilizer.reset()
                        displayedBoundingBox = null
                        latestRawBoundingBox = null
                        displayedBoxFrameReceivedNanos = null
                        boxHoldUntilMillis = 0L
                        displayedMatchResult = null
                        matchedOcrText = null
                        matchHoldUntilMillis = 0L
                        latestFrame = null
                        latestOcrText = null
                    },
                )
            }
            onDispose {
                view.previewStreamState.removeObserver(streamObserver)
                boundingBoxStabilizer.reset()
                cameraController.unbind()
            }
        } else {
            onDispose {
                boundingBoxStabilizer.reset()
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

        displayedBoundingBox?.let { boundingBox ->
            BoundingBoxOverlay(boundingBox = boundingBox)
        }
        CameraTopOverlay(
            pickupCode = pickupCode,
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
                        boundingBoxStabilizer.reset()
                        smoothingEnabled = !smoothingEnabled
                        displayedBoundingBox = if (
                            SystemClock.elapsedRealtime() < boxHoldUntilMillis
                        ) latestRawBoundingBox else null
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
                onStart = { scenario ->
                    benchmarkSummary = benchmarkRecorder.start(
                        type = if (scenario == BenchmarkScenario.MOTION) {
                            BenchmarkTestType.MOVING
                        } else {
                            BenchmarkTestType.STATIC
                        },
                        counters = frameAnalyzer.countersSnapshot(),
                        scenario = scenario,
                        target = pickupCode,
                    )
                    benchmarkActive = true
                },
                onStop = {
                    benchmarkSummary = benchmarkRecorder.stop(frameAnalyzer.countersSnapshot())
                    benchmarkActive = false
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 80.dp, end = 12.dp),
            )
        }
        if (showDebugDetails && adaptiveResolutionInfo != null) {
            AdaptiveResolutionControls(
                info = adaptiveResolutionInfo!!,
                onSelect = cameraController::setResolutionMode,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 80.dp, start = 12.dp),
            )
        }
        CameraStatusOverlay(
            cameraStatus = cameraStatus,
            frameMetadata = latestFrame,
            analysisResolutionInfo = analysisResolutionInfo,
            adaptiveResolutionInfo = adaptiveResolutionInfo,
            latestOcrText = latestOcrText,
            latestOcrProcessingTimeMs = latestOcrProcessingTimeMs,
            ocrProcessedCount = ocrProcessedCount,
            ocrErrorMessage = ocrErrorMessage,
            pickupCode = pickupCode,
            displayedMatchResult = displayedMatchResult,
            matchedOcrText = matchedOcrText,
            latestMatchingTimeNanos = latestMatchingTimeNanos,
            showDebugDetails = showDebugDetails,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun AdaptiveResolutionControls(
    info: AdaptiveResolutionDebugInfo,
    onSelect: (AnalysisResolutionMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = modifier.testTag("adaptive_resolution_controls")) {
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(
                    if (info.mode == AnalysisResolutionMode.Auto) "Resolution: AUTO ▾"
                    else "Resolution: Force Tier ${info.tier} ▾",
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("AUTO") }, onClick = {
                    expanded = false
                    onSelect(AnalysisResolutionMode.Auto)
                })
                info.candidates.forEachIndexed { index, candidate ->
                    DropdownMenuItem(
                        text = { Text("Tier $index — ${candidate.width}×${candidate.height}") },
                        onClick = {
                            expanded = false
                            onSelect(AnalysisResolutionMode.ForceTier(index))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BenchmarkControls(
    active: Boolean,
    summary: BenchmarkSegmentSummary?,
    onStart: (BenchmarkScenario) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedScenario by remember { mutableStateOf(BenchmarkScenario.BASELINE) }
    var scenarioMenuExpanded by remember { mutableStateOf(false) }
    Card(modifier = modifier.testTag("benchmark_controls")) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (active) {
                TextButton(onClick = onStop, modifier = Modifier.testTag("benchmark_stop")) {
                    Text("Stop Benchmark")
                }
            } else {
                Box {
                    TextButton(
                        onClick = { scenarioMenuExpanded = true },
                        modifier = Modifier.testTag("benchmark_scenario_selector"),
                    ) { Text("Scenario: ${selectedScenario.name} ▾") }
                    DropdownMenu(
                        expanded = scenarioMenuExpanded,
                        onDismissRequest = { scenarioMenuExpanded = false },
                    ) {
                        BenchmarkScenario.entries.forEach { scenario ->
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
                TextButton(
                    onClick = { onStart(selectedScenario) },
                    modifier = Modifier.testTag("benchmark_start"),
                ) { Text("Start Benchmark") }
            }
            if (summary != null) {
                val style = MaterialTheme.typography.labelSmall
                Text(if (active) "Benchmark: running" else "Benchmark: stopped", style = style)
                Text("ID: ${summary.id}", style = style, maxLines = 1)
                Text("${summary.scenario} · ${summary.type} · ${summary.intervalMs} ms", style = style)
                Text("Target: ${summary.target} · ${summary.durationSeconds.toInt()} s", style = style)
                Text("OCR: ${summary.ocrProcessed} · ${"%.1f".format(summary.actualOcrRate)} /s", style = style)
                Text("OCR median: ${summary.ocrProcessing?.median?.toInt() ?: "—"} ms", style = style)
                Text("Visible box age: ${summary.visibleBoxAge?.median?.toInt() ?: "—"} ms", style = style)
                Text("Match / No match: ${summary.matchCount} / ${summary.noMatchCount}", style = style)
                Text("Failure / Busy / Interval: ${summary.ocrFailures} / ${summary.busySkipped} / ${summary.intervalSkipped}", style = style)
            }
        }
    }
}

@Composable
private fun CameraTopOverlay(
    pickupCode: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(
                text = stringResource(R.string.back),
                color = Color.White,
            )
        }
        Column {
            Text(
                text = stringResource(R.string.searching_for),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.78f),
            )
            Text(
                text = pickupCode,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun CameraStatusOverlay(
    cameraStatus: CameraStatus,
    frameMetadata: FrameMetadata?,
    analysisResolutionInfo: AnalysisResolutionInfo?,
    adaptiveResolutionInfo: AdaptiveResolutionDebugInfo?,
    latestOcrText: String?,
    latestOcrProcessingTimeMs: Long?,
    ocrProcessedCount: Long,
    ocrErrorMessage: String?,
    pickupCode: String,
    displayedMatchResult: PickupCodeMatchResult?,
    matchedOcrText: String?,
    latestMatchingTimeNanos: Long?,
    showDebugDetails: Boolean,
    modifier: Modifier = Modifier,
) {
    val isFound = displayedMatchResult != null
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFound) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (isFound) {
                    stringResource(R.string.target_found, pickupCode)
                } else {
                    stringResource(R.string.target_searching, pickupCode)
                },
                style = MaterialTheme.typography.headlineSmall,
                color = if (isFound) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.testTag("target_match_status"),
            )
            if (cameraStatus is CameraStatus.Error) {
                Text(text = cameraStatus.message, color = MaterialTheme.colorScheme.error)
            }
            if (ocrErrorMessage != null) {
                Text(
                    text = ocrErrorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                )
            }
            if (showDebugDetails) {
            Text(
                text = when (cameraStatus) {
                    CameraStatus.Initializing -> stringResource(R.string.camera_status_initializing)
                    CameraStatus.Bound -> stringResource(R.string.camera_status_ready)
                    CameraStatus.Streaming -> stringResource(R.string.camera_status_streaming)
                    is CameraStatus.Error -> stringResource(R.string.camera_status_error)
                },
                style = MaterialTheme.typography.labelSmall,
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
                    modifier = Modifier.testTag("frame_metadata"),
                )
            }
            analysisResolutionInfo?.let { resolution ->
                Text(
                    text = "Requested analysis: ${resolution.requested.width} × " +
                        "${resolution.requested.height}",
                    style = MaterialTheme.typography.labelSmall,
                )
                val actual = resolution.selectedByCameraX
                Text(
                    text = "Actual analysis: ${actual?.width ?: "—"} × " +
                        "${actual?.height ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            adaptiveResolutionInfo?.let { info ->
                val performance = info.performance
                Text(
                    text = "Resolution: ${if (info.mode == AnalysisResolutionMode.Auto) "AUTO" else "FORCED"} " +
                        "· Tier ${info.tier + 1}/${info.candidates.size} · ${info.state}",
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    text = "OCR p50/p90: ${performance?.medianMs ?: "—"}/" +
                        "${performance?.p90Ms ?: "—"} ms · Rate: " +
                        "${performance?.let { "%.1f".format(it.ocrRate) } ?: "—"}/s",
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    text = "Busy: ${performance?.let { "%.0f".format(it.busyRatio * 100) } ?: "—"}% " +
                        "· Frames/OCR: ${performance?.framesReceived ?: "—"}/" +
                        "${performance?.ocrProcessed ?: "—"} · Skip: " +
                        "${performance?.intervalSkipped ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (isFound && matchedOcrText != null) {
                Text(
                    text = stringResource(R.string.target_recognized_content, matchedOcrText),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    modifier = Modifier.testTag("target_matched_text"),
                )
            }
            if (latestMatchingTimeNanos != null) {
                Text(
                    text = stringResource(
                        R.string.target_matching_time,
                        latestMatchingTimeNanos.toRoundedUpMicroseconds(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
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
                color = if (ocrErrorMessage == null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.testTag("ocr_status"),
            )
            Text(
                text = stringResource(
                    R.string.ocr_latest_text,
                    latestOcrText ?: stringResource(R.string.ocr_no_text_yet),
                ),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                modifier = Modifier.testTag("ocr_latest_text"),
            )
            if (latestOcrProcessingTimeMs != null) {
                Text(
                    text = stringResource(
                        R.string.ocr_processing_time,
                        latestOcrProcessingTimeMs,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("ocr_processing_time"),
                )
            }
            Text(
                text = stringResource(R.string.ocr_processed_count, ocrProcessedCount),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("ocr_processed_count"),
            )
            }
        }
    }
}

private data class CoordinateDebugInfo(
    val frameSequence: Long,
    val generation: Long,
    val imageSize: String,
    val rotationDegrees: Int,
    val proxyCropRect: String,
    val mediaImageCropRect: String,
    val logicalSize: String,
    val matchedText: String,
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
private const val FOUND_HOLD_DURATION_MILLIS = FoundFeedbackConfig.FOUND_HOLD_MS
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
