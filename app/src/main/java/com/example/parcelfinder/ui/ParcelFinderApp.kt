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
            onPickupCodeChange = parcelFinderViewModel::updatePickupCode,
            onStartSearching = parcelFinderViewModel::startSearching,
        )

        ParcelFinderDestination.SEARCH -> CameraScreen(
            pickupCode = parcelFinderViewModel.pickupCode,
            ocrEngineFactory = { MlKitOcrEngine() },
            permissionRequestAlreadyMade = parcelFinderViewModel.cameraPermissionRequested,
            onPermissionRequestStarted = parcelFinderViewModel::markCameraPermissionRequested,
            onTargetMatched = parcelFinderViewModel::onTargetMatched,
            onTargetNotMatched = parcelFinderViewModel::onTargetNotMatched,
            onBack = parcelFinderViewModel::endSearching,
        )
    }
}
