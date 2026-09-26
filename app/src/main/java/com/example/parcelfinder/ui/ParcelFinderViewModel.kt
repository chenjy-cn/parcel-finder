package com.example.parcelfinder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.parcelfinder.domain.feedback.FoundFeedbackController
import com.example.parcelfinder.domain.feedback.FoundFeedbackSnapshot
import com.example.parcelfinder.domain.feedback.FoundFeedbackState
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
    private var searchSessionId: Long = savedStateHandle[KEY_SEARCH_SESSION_ID] ?: 0L
    private val foundFeedbackController = FoundFeedbackController(
        initialSnapshot = FoundFeedbackSnapshot(
            sessionId = savedStateHandle[KEY_FEEDBACK_SESSION_ID] ?: 0L,
            target = savedStateHandle[KEY_FEEDBACK_TARGET] ?: "",
            state = savedStateHandle.get<String>(KEY_FEEDBACK_STATE)
                ?.let { name -> FoundFeedbackState.entries.firstOrNull { it.name == name } }
                ?: FoundFeedbackState.SEARCHING,
            foundUntilElapsedMs = savedStateHandle[KEY_FEEDBACK_UNTIL] ?: 0L,
        ),
    )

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
        searchSessionId += 1L
        savedStateHandle[KEY_SEARCH_SESSION_ID] = searchSessionId
        foundFeedbackController.resetForSession(searchSessionId, pickupCode)
        saveFeedbackSnapshot()
        updateDestination(ParcelFinderDestination.SEARCH)
    }

    fun endSearching() {
        foundFeedbackController.reset()
        saveFeedbackSnapshot()
        updateDestination(ParcelFinderDestination.HOME)
    }

    /** true 只表示本 Search Session 的一次新 FOUND 转换，应触发一次反馈。 */
    fun onTargetMatched(nowElapsedMs: Long): Boolean {
        val shouldNotify = foundFeedbackController.onMatch(searchSessionId, pickupCode, nowElapsedMs)
        saveFeedbackSnapshot()
        return shouldNotify
    }

    fun onTargetNotMatched(nowElapsedMs: Long) {
        val before = foundFeedbackController.snapshot()
        foundFeedbackController.onNoMatch(searchSessionId, pickupCode, nowElapsedMs)
        if (before != foundFeedbackController.snapshot()) saveFeedbackSnapshot()
    }

    fun markCameraPermissionRequested() {
        cameraPermissionRequested = true
        savedStateHandle[KEY_CAMERA_PERMISSION_REQUESTED] = true
    }

    private fun updateDestination(value: ParcelFinderDestination) {
        destination = value
        savedStateHandle[KEY_DESTINATION] = value.name
    }

    private fun saveFeedbackSnapshot() {
        val snapshot = foundFeedbackController.snapshot()
        savedStateHandle[KEY_FEEDBACK_SESSION_ID] = snapshot.sessionId
        savedStateHandle[KEY_FEEDBACK_TARGET] = snapshot.target
        savedStateHandle[KEY_FEEDBACK_STATE] = snapshot.state.name
        savedStateHandle[KEY_FEEDBACK_UNTIL] = snapshot.foundUntilElapsedMs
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
        const val KEY_SEARCH_SESSION_ID = "search_session_id"
        const val KEY_FEEDBACK_SESSION_ID = "feedback_session_id"
        const val KEY_FEEDBACK_TARGET = "feedback_target"
        const val KEY_FEEDBACK_STATE = "feedback_state"
        const val KEY_FEEDBACK_UNTIL = "feedback_until"
    }
}
