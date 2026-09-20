package com.example.parcelfinder.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.parcelfinder.domain.pickup.PickupCodeRules
import com.example.parcelfinder.ocr.mlkit.MlKitOcrEngine
import com.example.parcelfinder.ui.camera.CameraScreen
import com.example.parcelfinder.ui.home.HomeScreen

private enum class ParcelFinderDestination {
    HOME,
    SEARCH,
}

@Composable
fun ParcelFinderApp() {
    var destination by rememberSaveable { mutableStateOf(ParcelFinderDestination.HOME) }
    var pickupCode by rememberSaveable { mutableStateOf("") }
    var cameraPermissionRequested by rememberSaveable { mutableStateOf(false) }

    when (destination) {
        ParcelFinderDestination.HOME -> HomeScreen(
            pickupCode = pickupCode,
            onPickupCodeChange = { pickupCode = it },
            onStartSearching = {
                val validation = PickupCodeRules.validate(pickupCode)
                if (validation.isValid) {
                    pickupCode = validation.normalizedCode
                    destination = ParcelFinderDestination.SEARCH
                }
            },
        )

        ParcelFinderDestination.SEARCH -> CameraScreen(
            pickupCode = pickupCode,
            ocrEngineFactory = { MlKitOcrEngine() },
            permissionRequestAlreadyMade = cameraPermissionRequested,
            onPermissionRequestStarted = { cameraPermissionRequested = true },
            onBack = { destination = ParcelFinderDestination.HOME },
        )
    }
}
