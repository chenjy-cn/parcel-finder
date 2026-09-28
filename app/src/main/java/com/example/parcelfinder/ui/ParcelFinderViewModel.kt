package com.example.parcelfinder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.parcelfinder.domain.feedback.FoundFeedbackSnapshot
import com.example.parcelfinder.domain.feedback.FoundFeedbackState
import com.example.parcelfinder.domain.feedback.MultiTargetFoundFeedback
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.domain.pickup.SearchTargetList
import com.example.parcelfinder.domain.pickup.TargetAddResult

enum class ParcelFinderDestination { HOME, SEARCH }

/** 只持久化目标与反馈状态；Camera、OCR 与 Preview 坐标框在恢复后重新创建。 */
class ParcelFinderViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    private var searchSessionId: Long = savedStateHandle[KEY_SEARCH_SESSION_ID] ?: 0L
    private val feedback = MultiTargetFoundFeedback()

    var destination by mutableStateOf(savedDestination())
        private set

    var pickupCode by mutableStateOf(savedStateHandle[KEY_PICKUP_CODE] ?: "")
        private set

    var targets by mutableStateOf(restoreTargets())
        private set

    var targetStates by mutableStateOf<Map<String, FoundFeedbackState>>(emptyMap())
        private set

    var cameraPermissionRequested by mutableStateOf(
        savedStateHandle[KEY_CAMERA_PERMISSION_REQUESTED] ?: false,
    )
        private set

    init {
        val restored = savedStateHandle.get<ArrayList<String>>(KEY_FEEDBACK_SNAPSHOTS)
            ?.mapNotNull(::decodeSnapshot).orEmpty()
        if (restored.isNotEmpty()) {
            feedback.restore(restored)
        } else if (destination == ParcelFinderDestination.SEARCH && targets.size == 1) {
            // 升级自单目标版本时保留已建立的 Search Session 与 Found Hold。
            feedback.restore(listOf(FoundFeedbackSnapshot(
                sessionId = savedStateHandle[KEY_FEEDBACK_SESSION_ID] ?: searchSessionId,
                target = savedStateHandle[KEY_FEEDBACK_TARGET] ?: targets.first().id,
                state = savedStateHandle.get<String>(KEY_FEEDBACK_STATE)
                    ?.let { name -> FoundFeedbackState.entries.firstOrNull { it.name == name } }
                    ?: FoundFeedbackState.SEARCHING,
                foundUntilElapsedMs = savedStateHandle[KEY_FEEDBACK_UNTIL] ?: 0L,
            )))
        }
        targetStates = feedback.states()
    }

    fun updatePickupCode(value: String) {
        pickupCode = value
        savedStateHandle[KEY_PICKUP_CODE] = value
    }

    fun addTarget(): TargetAddResult {
        val (updated, result) = SearchTargetList.add(targets, pickupCode)
        if (result == TargetAddResult.ADDED) {
            targets = updated
            saveTargets()
            updatePickupCode("")
        }
        return result
    }

    fun removeTarget(id: String) {
        if (destination != ParcelFinderDestination.HOME) return
        targets = targets.filterNot { it.id == id }
        saveTargets()
    }

    /** 可直接输入一个码后开始，以保持旧版单目标操作习惯。 */
    fun startSearching(): Boolean {
        if (pickupCode.isNotBlank()) {
            val result = addTarget()
            if (result != TargetAddResult.ADDED && result != TargetAddResult.DUPLICATE) return false
            if (result == TargetAddResult.DUPLICATE) updatePickupCode("")
        }
        if (targets.isEmpty()) return false
        searchSessionId += 1L
        savedStateHandle[KEY_SEARCH_SESSION_ID] = searchSessionId
        feedback.resetForSession(searchSessionId, targets)
        persistFeedback()
        updateDestination(ParcelFinderDestination.SEARCH)
        return true
    }

    fun endSearching() {
        feedback.clear()
        persistFeedback()
        updateDestination(ParcelFinderDestination.HOME)
    }

    /** 同一 OCR Frame 的新命中聚合为一次物理震动请求。 */
    fun onFrameMatches(matchedIds: Set<String>, nowElapsedMs: Long): Boolean {
        val shouldVibrate = feedback.update(searchSessionId, targets, matchedIds, nowElapsedMs)
        persistFeedback()
        return shouldVibrate
    }

    // 保留单目标 API，供既有行为测试及 N=1 调用验证。
    fun onTargetMatched(nowElapsedMs: Long): Boolean =
        onFrameMatches(targets.firstOrNull()?.let { setOf(it.id) }.orEmpty(), nowElapsedMs)

    fun onTargetNotMatched(nowElapsedMs: Long) {
        onFrameMatches(emptySet(), nowElapsedMs)
    }

    fun markCameraPermissionRequested() {
        cameraPermissionRequested = true
        savedStateHandle[KEY_CAMERA_PERMISSION_REQUESTED] = true
    }

    private fun persistFeedback() {
        targetStates = feedback.states()
        savedStateHandle[KEY_FEEDBACK_SNAPSHOTS] = ArrayList(feedback.snapshots().map(::encodeSnapshot))
    }

    private fun saveTargets() {
        savedStateHandle[KEY_TARGET_CODES] = ArrayList(targets.map { it.code })
    }

    private fun restoreTargets(): List<SearchTarget> {
        val saved = savedStateHandle.get<ArrayList<String>>(KEY_TARGET_CODES)
        if (saved != null) return saved.distinct().take(SearchTargetList.MAX_TARGETS)
            .map { SearchTarget(it, it) }
        // 旧版本只有一个 pickupCode；仅在已有 Search Session 时迁移，Home 保持草稿。
        val oldCode = savedStateHandle.get<String>(KEY_PICKUP_CODE).orEmpty()
        return if (destination == ParcelFinderDestination.SEARCH) {
            SearchTargetList.add(emptyList(), oldCode).first
        } else emptyList()
    }

    private fun updateDestination(value: ParcelFinderDestination) {
        destination = value
        savedStateHandle[KEY_DESTINATION] = value.name
    }

    private fun savedDestination(): ParcelFinderDestination = savedStateHandle.get<String>(KEY_DESTINATION)
        ?.let { name -> ParcelFinderDestination.entries.firstOrNull { it.name == name } }
        ?: ParcelFinderDestination.HOME

    private fun encodeSnapshot(snapshot: FoundFeedbackSnapshot): String =
        "${snapshot.sessionId}|${snapshot.target}|${snapshot.state.name}|${snapshot.foundUntilElapsedMs}"

    private fun decodeSnapshot(raw: String): FoundFeedbackSnapshot? {
        val parts = raw.split('|')
        if (parts.size != 4) return null
        val sessionId = parts[0].toLongOrNull() ?: return null
        val target = parts[1]
        if (targets.none { it.id == target }) return null
        val state = FoundFeedbackState.entries.firstOrNull { it.name == parts[2] } ?: return null
        val until = parts[3].toLongOrNull() ?: return null
        return FoundFeedbackSnapshot(sessionId, target, state, until)
    }

    private companion object {
        const val KEY_DESTINATION = "destination"
        const val KEY_PICKUP_CODE = "pickup_code"
        const val KEY_TARGET_CODES = "target_codes"
        const val KEY_CAMERA_PERMISSION_REQUESTED = "camera_permission_requested"
        const val KEY_SEARCH_SESSION_ID = "search_session_id"
        const val KEY_FEEDBACK_SNAPSHOTS = "multi_target_feedback"
        const val KEY_FEEDBACK_SESSION_ID = "feedback_session_id"
        const val KEY_FEEDBACK_TARGET = "feedback_target"
        const val KEY_FEEDBACK_STATE = "feedback_state"
        const val KEY_FEEDBACK_UNTIL = "feedback_until"
    }
}
