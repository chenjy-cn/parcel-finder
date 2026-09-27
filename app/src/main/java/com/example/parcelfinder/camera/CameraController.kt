package com.example.parcelfinder.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

sealed interface CameraStatus {
    data object Initializing : CameraStatus

    data object Bound : CameraStatus

    data object Streaming : CameraStatus

    data class Error(val message: String) : CameraStatus
}

class CameraController(context: Context) : AutoCloseable {
    private val applicationContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(applicationContext)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val sessionVersion = AtomicInteger(0)

    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null

    @OptIn(markerClass = [ExperimentalCamera2Interop::class])
    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        analyzer: ImageAnalysis.Analyzer,
        onStatusChanged: (CameraStatus) -> Unit,
        onAnalysisResolution: (AnalysisResolutionInfo) -> Unit,
    ) {
        val requestedSession = sessionVersion.incrementAndGet()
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
                    val yuvSizes = checkNotNull(streamMap.getOutputSizes(ImageFormat.YUV_420_888)) {
                        "Back camera has no YUV_420_888 output sizes"
                    }
                    val candidates = CameraAnalysisResolutionPolicy.orderedCandidates(yuvSizes)
                    val requestedSize = checkNotNull(
                        CameraAnalysisResolutionPolicy.requestedSize(yuvSizes),
                    ) { "Back camera has no usable YUV_420_888 output sizes" }
                    val maxStillSize = streamMap.getOutputSizes(ImageFormat.JPEG)
                        ?.let(CameraAnalysisResolutionPolicy::orderedCandidates)
                        ?.firstOrNull()
                    Log.i(
                        TAG,
                        "Back camera YUV candidates=$candidates; highestJPEG=$maxStillSize; " +
                            "requestedAnalysis=$requestedSize",
                    )

                    val preview = Preview.Builder()
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(CameraAnalysisResolutionPolicy.selector(requestedSize))
                        // 只保留最新帧，避免未来 OCR 处理较慢时产生帧积压和高延迟。
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, analyzer) }

                    val viewPort = checkNotNull(previewView.viewPort) {
                        "PreviewView layout is not ready"
                    }
                    val useCaseGroup = UseCaseGroup.Builder()
                        // Preview 与 ImageAnalysis 共用 ViewPort，保证官方坐标变换考虑相同裁剪区域。
                        .setViewPort(viewPort)
                        .addUseCase(preview)
                        .addUseCase(analysis)
                        .build()

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        useCaseGroup,
                    )

                    cameraProvider = provider
                    imageAnalysis = analysis
                    val resolutionInfo = AnalysisResolutionInfo(
                        requested = requestedSize,
                        selectedByCameraX = analysis.resolutionInfo?.resolution,
                        previewSelectedByCameraX = preview.resolutionInfo?.resolution,
                    )
                    Log.i(TAG, "Bound resolutions=$resolutionInfo")
                    onAnalysisResolution(resolutionInfo)
                    onStatusChanged(CameraStatus.Bound)
                } catch (exception: Exception) {
                    Log.e(TAG, "CameraX 绑定失败", exception)
                    onStatusChanged(
                        CameraStatus.Error(exception.message ?: "Camera initialization failed"),
                    )
                }
            },
            mainExecutor,
        )
    }

    fun unbind() {
        sessionVersion.incrementAndGet()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        cameraProvider?.unbindAll()
        cameraProvider = null
    }

    override fun close() {
        unbind()
        analysisExecutor.shutdown()
    }

    private companion object {
        const val TAG = "ParcelCamera"
    }
}
