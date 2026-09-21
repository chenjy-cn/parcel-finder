package com.example.parcelfinder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.parcelfinder.domain.pickup.PickupCodeRules

enum class ParcelFinderDestination {
    HOME,
    SEARCH,
}

/**
 * 保存用户主动建立的 Search Session。
 *
 * Camera 和 OCR Runtime 对象不进入 SavedState；页面恢复后由生命周期重新创建并绑定。
 */
class ParcelFinderViewModel(
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    var destination by mutableStateOf(savedDestination())
        private set

    var pickupCode by mutableStateOf(savedStateHandle[KEY_PICKUP_CODE] ?: "")
        private set

    var cameraPermissionRequested by mutableStateOf(
        savedStateHandle[KEY_CAMERA_PERMISSION_REQUESTED] ?: false,
    )
        private set

    fun updatePickupCode(value: String) {
        pickupCode = value
        savedStateHandle[KEY_PICKUP_CODE] = value
    }

    fun startSearching() {
        val validation = PickupCodeRules.validate(pickupCode)
        if (!validation.isValid) return

        updatePickupCode(validation.normalizedCode)
        updateDestination(ParcelFinderDestination.SEARCH)
    }

    fun endSearching() {
        updateDestination(ParcelFinderDestination.HOME)
    }

    fun markCameraPermissionRequested() {
        cameraPermissionRequested = true
        savedStateHandle[KEY_CAMERA_PERMISSION_REQUESTED] = true
    }

    private fun updateDestination(value: ParcelFinderDestination) {
        destination = value
        savedStateHandle[KEY_DESTINATION] = value.name
    }

    private fun savedDestination(): ParcelFinderDestination = savedStateHandle
        .get<String>(KEY_DESTINATION)
        ?.let { savedValue ->
            ParcelFinderDestination.entries.firstOrNull { it.name == savedValue }
        }
        ?: ParcelFinderDestination.HOME

    private companion object {
        const val KEY_DESTINATION = "destination"
        const val KEY_PICKUP_CODE = "pickup_code"
        const val KEY_CAMERA_PERMISSION_REQUESTED = "camera_permission_requested"
    }
}
