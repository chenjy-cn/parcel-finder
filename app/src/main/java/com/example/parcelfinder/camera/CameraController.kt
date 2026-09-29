package com.example.parcelfinder.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

sealed interface CameraStatus {
    data object Initializing : CameraStatus
    data object Bound : CameraStatus
    data object Streaming : CameraStatus
    data class Error(val message: String) : CameraStatus
}

data class AdaptiveResolutionDebugInfo(
    val candidates: List<AnalysisDimensions>,
    val mode: AnalysisResolutionMode,
    val tier: Int,
    val requested: AnalysisDimensions,
    val actual: AnalysisDimensions?,
    val state: ResolutionState,
    val performance: ResolutionPerformanceWindow?,
    val cameraErrorEvents: Long,
)

class CameraController(context: Context) : AutoCloseable {
    private data class Binding(
        val lifecycleOwner: LifecycleOwner,
        val previewView: PreviewView,
        val analyzer: FrameAnalyzer,
        val onStatusChanged: (CameraStatus) -> Unit,
        val onAnalysisResolution: (AnalysisResolutionInfo) -> Unit,
        val onAdaptiveInfo: (AdaptiveResolutionDebugInfo) -> Unit,
        val onResolutionChanging: () -> Unit,
    )

    private val applicationContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(applicationContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val sessionVersion = AtomicInteger(0)
    private val resolutionConfig = AdaptiveAnalysisResolutionController.Config()
    private val lastKnownGoodStore = LastKnownGoodResolutionStore(applicationContext)
    private val ocrProcessingTimes = ArrayDeque<Long>()
    private val cameraErrorTimes = ArrayDeque<Long>()

    private var binding: Binding? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var adaptive: AdaptiveAnalysisResolutionController? = null
    private var cameraId: String? = null
    private var actualSize: AnalysisDimensions? = null
    private var windowStartMs = 0L
    private var windowStartCounters: FrameCounters? = null
    private var cameraInfoWithObserver: CameraInfo? = null
    private var cameraStateObserver: Observer<CameraState>? = null
    private var cameraErrorEvents = 0L

    private val monitor = object : Runnable {
        override fun run() {
            val currentBinding = binding ?: return
            val controller = adaptive ?: return
            val startCounters = windowStartCounters ?: return
            val now = SystemClock.elapsedRealtime()
            val counters = currentBinding.analyzer.countersSnapshot()
            val window = ResolutionPerformanceWindow(
                durationMs = now - windowStartMs,
                framesReceived = (counters.received - startCounters.received).coerceAtLeast(0),
                ocrProcessed = (counters.succeeded + counters.failed -
                    startCounters.succeeded - startCounters.failed).coerceAtLeast(0),
                ocrFailures = (counters.failed - startCounters.failed).coerceAtLeast(0),
                busySkipped = (counters.skippedBusy - startCounters.skippedBusy).coerceAtLeast(0),
                intervalSkipped = (counters.skippedInterval -
                    startCounters.skippedInterval).coerceAtLeast(0),
                ocrProcessingTimesMs = ocrProcessingTimes.toList(),
            )
            if (window.durationMs >= resolutionConfig.evaluationWindowMs) {
                val shouldDowngrade = controller.evaluate(window, now)
                if (shouldDowngrade) {
                    Log.w(TAG, "Sustained pipeline overload; downgrading to tier ${controller.currentTier}")
                    publishDebug(window)
                    bindCurrentTier()
                    return
                }
                if (controller.mode == AnalysisResolutionMode.Auto &&
                    controller.consecutiveStableWindows >= 2
                ) {
                    val stableSize = actualSize
                    val id = cameraId
                    if (stableSize != null && id != null && stableSize in controller.candidates) {
                        lastKnownGoodStore.recordStable(id, stableSize)
                    }
                }
                windowStartMs = now
                windowStartCounters = counters
                ocrProcessingTimes.clear()
            }
            publishDebug(window)
            mainHandler.postDelayed(this, MONITOR_TICK_MS)
        }
    }

    @OptIn(markerClass = [ExperimentalCamera2Interop::class])
    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        analyzer: FrameAnalyzer,
        onStatusChanged: (CameraStatus) -> Unit,
        onAnalysisResolution: (AnalysisResolutionInfo) -> Unit,
        onAdaptiveInfo: (AdaptiveResolutionDebugInfo) -> Unit,
        onResolutionChanging: () -> Unit,
    ) {
        val requestedSession = sessionVersion.incrementAndGet()
        binding = Binding(
            lifecycleOwner, previewView, analyzer, onStatusChanged,
            onAnalysisResolution, onAdaptiveInfo, onResolutionChanging,
        )
        onStatusChanged(CameraStatus.Initializing)

        val providerFuture = ProcessCameraProvider.getInstance(applicationContext)
        providerFuture.addListener(
            {
                if (requestedSession != sessionVersion.get()) return@addListener
                try {
                    val provider = providerFuture.get()
                    if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        onStatusChanged(CameraStatus.Error("No back camera is available"))
                        return@addListener
                    }
                    val cameraInfo = Camera2CameraInfo.from(
                        provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA),
                    )
                    val streamMap = checkNotNull(
                        cameraInfo.getCameraCharacteristic(
                            CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP,
                        ),
                    ) { "Back camera has no stream configuration map" }
                    val allYuv = checkNotNull(streamMap.getOutputSizes(ImageFormat.YUV_420_888)) {
                        "Back camera has no YUV_420_888 output sizes"
                    }
                    val realtimeYuv = allYuv.filter { size ->
                        val minDuration = streamMap.getOutputMinFrameDuration(
                            ImageFormat.YUV_420_888,
                            size,
                        )
                        minDuration == 0L ||
                            minDuration <= CameraAnalysisResolutionPolicy.MAX_SINGLE_STREAM_FRAME_DURATION_NS
                    }.toTypedArray()
                    val sizes = CameraAnalysisResolutionPolicy.orderedCandidates(
                        if (realtimeYuv.isNotEmpty()) realtimeYuv else allYuv,
                    )
                    check(sizes.isNotEmpty()) { "Back camera has no usable realtime YUV sizes" }
                    val dimensions = sizes.map { AnalysisDimensions(it.width, it.height) }
                    val id = cameraInfo.cameraId
                    val initialTier = lastKnownGoodStore.initialTier(
                        id, dimensions, System.currentTimeMillis(),
                    )
                    adaptive = AdaptiveAnalysisResolutionController(
                        dimensions, initialTier, config = resolutionConfig,
                    )
                    cameraId = id
                    cameraProvider = provider
                    val maxStill = streamMap.getOutputSizes(ImageFormat.JPEG)
                        ?.maxByOrNull { it.width.toLong() * it.height }
                    Log.i(TAG, "Camera=$id YUV tiers=$dimensions; highestJPEG=$maxStill; startTier=$initialTier")
                    bindCurrentTier()
                } catch (exception: Exception) {
                    cameraErrorEvents++
                    Log.e(TAG, "Camera capability query failed", exception)
                    onStatusChanged(CameraStatus.Error(exception.message ?: "Camera initialization failed"))
                }
            },
            mainExecutor,
        )
    }

    fun setResolutionMode(mode: AnalysisResolutionMode) {
        val controller = adaptive ?: return
        if (controller.setMode(mode)) {
            Log.i(TAG, "Debug resolution mode=$mode tier=${controller.currentTier}")
            bindCurrentTier()
        }
    }

    /** Main-thread callback from OCR completion; samples are kept only for the current 5s window. */
    fun recordOcrProcessingTime(processingTimeMs: Long) {
        if (binding == null) return
        ocrProcessingTimes.addLast(processingTimeMs)
        if (ocrProcessingTimes.size > MAX_OCR_SAMPLES) ocrProcessingTimes.removeFirst()
    }

    private fun bindCurrentTier() {
        val currentBinding = binding ?: return
        val provider = cameraProvider ?: return
        val controller = adaptive ?: return
        stopMonitor()
        removeCameraStateObserver()
        currentBinding.onResolutionChanging()
        currentBinding.analyzer.invalidatePendingResults()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null

        while (true) {
            val requested = controller.requestedSize()
            val requestedSize = Size(requested.width, requested.height)
            val preview = Preview.Builder()
                .setResolutionSelector(CameraAnalysisResolutionPolicy.previewSelector(requestedSize))
                .build().also {
                it.surfaceProvider = currentBinding.previewView.surfaceProvider
            }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(CameraAnalysisResolutionPolicy.selector(requestedSize))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(analysisExecutor, currentBinding.analyzer) }
            try {
                val viewPort = checkNotNull(currentBinding.previewView.viewPort) {
                    "PreviewView layout is not ready"
                }
                val group = UseCaseGroup.Builder()
                    .setViewPort(viewPort)
                    .addUseCase(preview)
                    .addUseCase(analysis)
                    .build()
                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    currentBinding.lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    group,
                )
                val actual = analysis.resolutionInfo?.resolution
                val actualPreview = preview.resolutionInfo?.resolution
                if (actual != null && actualPreview != null &&
                    !CameraAnalysisResolutionPolicy.hasMatchingStreamAspect(
                        AnalysisDimensions(actual.width, actual.height),
                        AnalysisDimensions(actualPreview.width, actualPreview.height),
                    )
                ) {
                    throw IllegalStateException(
                        "Analysis $actual and Preview $actualPreview have mismatched stream aspect ratios",
                    )
                }
                imageAnalysis = analysis
                actualSize = actual?.let { AnalysisDimensions(it.width, it.height) }
                controller.onBindSucceeded()
                currentBinding.onAnalysisResolution(
                    AnalysisResolutionInfo(
                        requested = requestedSize,
                        selectedByCameraX = actual,
                        previewSelectedByCameraX = actualPreview,
                    ),
                )
                Log.i(
                    TAG,
                    "Bound tier=${controller.currentTier}/${controller.candidates.size} " +
                        "requested=$requestedSize actual=$actual preview=$actualPreview",
                )
                observeCameraErrors(camera.cameraInfo)
                resetMonitor(currentBinding.analyzer)
                publishDebug(null)
                currentBinding.onStatusChanged(CameraStatus.Bound)
                return
            } catch (exception: Exception) {
                cameraErrorEvents++
                analysis.clearAnalyzer()
                Log.w(TAG, "Bind failed for tier=${controller.currentTier} requested=$requestedSize", exception)
                if (!controller.onBindFailure()) {
                    currentBinding.onStatusChanged(
                        CameraStatus.Error("No supported Preview + Analysis resolution: ${exception.message}"),
                    )
                    publishDebug(null)
                    return
                }
                publishDebug(null)
            }
        }
    }

    private fun observeCameraErrors(info: CameraInfo) {
        val observer = Observer<CameraState> { state ->
            if (state.error == null) return@Observer
            cameraErrorEvents++
            publishDebug(null)
            val now = SystemClock.elapsedRealtime()
            cameraErrorTimes.addLast(now)
            while (cameraErrorTimes.isNotEmpty() && now - cameraErrorTimes.first() > CAMERA_ERROR_WINDOW_MS) {
                cameraErrorTimes.removeFirst()
            }
            if (cameraErrorTimes.size >= 2) {
                cameraErrorTimes.clear()
                mainHandler.post {
                    val controller = adaptive ?: return@post
                    if (controller.mode == AnalysisResolutionMode.Auto && controller.onBindFailure()) {
                        Log.w(TAG, "Repeated Camera errors; downgrading to tier ${controller.currentTier}")
                        bindCurrentTier()
                    }
                }
            }
        }
        cameraInfoWithObserver = info
        cameraStateObserver = observer
        info.cameraState.observe(binding!!.lifecycleOwner, observer)
    }

    private fun removeCameraStateObserver() {
        val info = cameraInfoWithObserver
        val observer = cameraStateObserver
        if (info != null && observer != null) info.cameraState.removeObserver(observer)
        cameraInfoWithObserver = null
        cameraStateObserver = null
        cameraErrorTimes.clear()
    }

    private fun resetMonitor(analyzer: FrameAnalyzer) {
        windowStartMs = SystemClock.elapsedRealtime()
        windowStartCounters = analyzer.countersSnapshot()
        ocrProcessingTimes.clear()
        mainHandler.postDelayed(monitor, MONITOR_TICK_MS)
    }

    private fun stopMonitor() {
        mainHandler.removeCallbacks(monitor)
        windowStartCounters = null
        ocrProcessingTimes.clear()
    }

    private fun publishDebug(performance: ResolutionPerformanceWindow?) {
        val controller = adaptive ?: return
        binding?.onAdaptiveInfo?.invoke(
            AdaptiveResolutionDebugInfo(
                candidates = controller.candidates,
                mode = controller.mode,
                tier = controller.currentTier,
                requested = controller.requestedSize(),
                actual = actualSize,
                state = controller.state,
                performance = performance,
                cameraErrorEvents = cameraErrorEvents,
            ),
        )
    }

    fun unbind() {
        sessionVersion.incrementAndGet()
        stopMonitor()
        removeCameraStateObserver()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        cameraProvider?.unbindAll()
        cameraProvider = null
        binding = null
        adaptive = null
        actualSize = null
    }

    override fun close() {
        unbind()
        analysisExecutor.shutdown()
    }

    private companion object {
        const val TAG = "ParcelCamera"
        const val MONITOR_TICK_MS = 1_000L
        const val CAMERA_ERROR_WINDOW_MS = 5_000L
        const val MAX_OCR_SAMPLES = 256
    }
}
