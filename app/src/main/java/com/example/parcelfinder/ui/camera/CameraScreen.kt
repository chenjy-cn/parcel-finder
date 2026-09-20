package com.example.parcelfinder.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.example.parcelfinder.R
import com.example.parcelfinder.camera.CameraController
import com.example.parcelfinder.camera.CameraStatus
import com.example.parcelfinder.camera.FrameAnalyzer
import com.example.parcelfinder.camera.FrameMetadata

@Composable
fun CameraScreen(
    pickupCode: String,
    permissionRequestAlreadyMade: Boolean,
    onPermissionRequestStarted: () -> Unit,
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
private fun CameraPreviewContent(
    pickupCode: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = context.findActivity() as LifecycleOwner
    val cameraController = remember { CameraController(context) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var cameraStatus by remember { mutableStateOf<CameraStatus>(CameraStatus.Initializing) }
    var latestFrame by remember { mutableStateOf<FrameMetadata?>(null) }
    val frameAnalyzer = remember {
        FrameAnalyzer(ContextCompat.getMainExecutor(context)) { metadata ->
            latestFrame = metadata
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
            cameraController.bind(
                lifecycleOwner = lifecycleOwner,
                previewView = view,
                analyzer = frameAnalyzer,
                onStatusChanged = { cameraStatus = it },
            )
            onDispose {
                view.previewStreamState.removeObserver(streamObserver)
                cameraController.unbind()
            }
        } else {
            onDispose { cameraController.unbind() }
        }
    }

    DisposableEffect(cameraController) {
        onDispose { cameraController.close() }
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

        CameraTopOverlay(
            pickupCode = pickupCode,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        CameraStatusOverlay(
            cameraStatus = cameraStatus,
            frameMetadata = latestFrame,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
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
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = when (cameraStatus) {
                    CameraStatus.Initializing -> stringResource(R.string.camera_status_initializing)
                    CameraStatus.Bound -> stringResource(R.string.camera_status_ready)
                    CameraStatus.Streaming -> stringResource(R.string.camera_status_streaming)
                    is CameraStatus.Error -> stringResource(R.string.camera_status_error)
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.testTag("camera_status"),
            )
            if (cameraStatus is CameraStatus.Error) {
                Text(
                    text = cameraStatus.message,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (frameMetadata != null) {
                Text(
                    text = stringResource(
                        R.string.camera_frame_metadata,
                        frameMetadata.width,
                        frameMetadata.height,
                        frameMetadata.rotationDegrees,
                        frameMetadata.sequence,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("frame_metadata"),
                )
            }
        }
    }
}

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
