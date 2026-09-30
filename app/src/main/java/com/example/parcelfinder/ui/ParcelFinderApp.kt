package com.example.parcelfinder.ui

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.parcelfinder.ocr.mlkit.MlKitOcrEngine
import com.example.parcelfinder.ocr.mlkit.MlKitChineseScreenshotOcrEngine
import com.example.parcelfinder.ui.camera.CameraScreen
import com.example.parcelfinder.ui.home.HomeScreen
import com.example.parcelfinder.ui.photo.PhotoSearchScreen
import com.example.parcelfinder.ui.theme.ParcelSystemBars

@Composable
fun ParcelFinderApp(
    parcelFinderViewModel: ParcelFinderViewModel,
) {
    ParcelSystemBars(camera = parcelFinderViewModel.destination == ParcelFinderDestination.SEARCH)
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (parcelFinderViewModel.destination) {
            ParcelFinderDestination.HOME -> HomeScreen(
                pickupCode = parcelFinderViewModel.pickupCode,
                targets = parcelFinderViewModel.targets,
                onPickupCodeChange = parcelFinderViewModel::updatePickupCode,
                onAddTarget = parcelFinderViewModel::addTarget,
                onRemoveTarget = parcelFinderViewModel::removeTarget,
                onStartSearching = parcelFinderViewModel::startSearching,
                onStartPhotoSearching = parcelFinderViewModel::startPhotoSearching,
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

            ParcelFinderDestination.PHOTO_SEARCH -> PhotoSearchScreen(
                latinOcrEngineFactory = { MlKitOcrEngine() },
                chineseOcrEngineFactory = { MlKitChineseScreenshotOcrEngine() },
                entryMode = parcelFinderViewModel.screenshotEntryMode,
                sharedImageRequest = parcelFinderViewModel.sharedImageRequest,
                onSharedImageRequestConsumed = parcelFinderViewModel::consumeSharedImageRequest,
                onScreenshotPickerChosen = parcelFinderViewModel::markScreenshotPickerChosen,
                onAddCandidates = parcelFinderViewModel::addImportedTargets,
                onStartCameraSearch = parcelFinderViewModel::startCameraSearchFromImport,
                onBack = parcelFinderViewModel::endPhotoSearching,
            )
        }
    }
}
