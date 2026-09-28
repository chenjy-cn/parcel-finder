package com.example.parcelfinder.ui

import androidx.compose.runtime.Composable
import com.example.parcelfinder.ocr.mlkit.MlKitOcrEngine
import com.example.parcelfinder.ui.camera.CameraScreen
import com.example.parcelfinder.ui.home.HomeScreen

@Composable
fun ParcelFinderApp(
    parcelFinderViewModel: ParcelFinderViewModel,
) {
    when (parcelFinderViewModel.destination) {
        ParcelFinderDestination.HOME -> HomeScreen(
            pickupCode = parcelFinderViewModel.pickupCode,
            targets = parcelFinderViewModel.targets,
            onPickupCodeChange = parcelFinderViewModel::updatePickupCode,
            onAddTarget = parcelFinderViewModel::addTarget,
            onRemoveTarget = parcelFinderViewModel::removeTarget,
            onStartSearching = parcelFinderViewModel::startSearching,
        )

        ParcelFinderDestination.SEARCH -> CameraScreen(
            targets = parcelFinderViewModel.targets,
            targetStates = parcelFinderViewModel.targetStates,
            ocrEngineFactory = { MlKitOcrEngine() },
            permissionRequestAlreadyMade = parcelFinderViewModel.cameraPermissionRequested,
            onPermissionRequestStarted = parcelFinderViewModel::markCameraPermissionRequested,
            onFrameMatches = parcelFinderViewModel::onFrameMatches,
            onBack = parcelFinderViewModel::endSearching,
        )
    }
}
