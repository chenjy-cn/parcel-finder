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
import com.example.parcelfinder.domain.pickup.SearchTargetSavedStateCodec
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.TargetAddResult

enum class ParcelFinderDestination { HOME, SEARCH, PHOTO_SEARCH }
enum class ScreenshotEntryMode { PICKER, SHARED }

/** Transient only: the caller's content Uri is never written to SavedStateHandle. */
data class SharedImageBatchRequest(val id: Long, val uriStrings: List<String>, val tooMany: Boolean = false)

data class ImportedTargetsResult(
    val added: Int,
    val duplicates: Int,
    val limitReached: Int,
    val enriched: Int = 0,
    val shelfConflicts: Int = 0,
)

/** 只持久化目标与反馈状态；Camera、OCR 与 Preview 坐标框在恢复后重新创建。 */
class ParcelFinderViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    private var searchSessionId: Long = savedStateHandle[KEY_SEARCH_SESSION_ID] ?: 0L
    private val feedback = MultiTargetFoundFeedback()

    var destination by mutableStateOf(savedDestination())
        private set

    var screenshotEntryMode by mutableStateOf(savedScreenshotEntryMode())
        private set

    var sharedImageRequest by mutableStateOf<SharedImageBatchRequest?>(null)
        private set

    private var nextSharedImageRequestId = 0L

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

    /** 截图导入必须允许从空 Target List 开始，且不自动提交 Home 输入草稿。 */
    fun startPhotoSearching(): Boolean {
        sharedImageRequest = null
        persistScreenshotEntryMode(ScreenshotEntryMode.PICKER)
        updateDestination(ParcelFinderDestination.PHOTO_SEARCH)
        return true
    }

    /** A fresh share replaces only the screenshot request, not the existing Target List. */
    fun startSharedImageBatch(uriStrings: List<String>, tooMany: Boolean = false) {
        nextSharedImageRequestId += 1L
        persistScreenshotEntryMode(ScreenshotEntryMode.SHARED)
        sharedImageRequest = SharedImageBatchRequest(nextSharedImageRequestId, uriStrings, tooMany)
        updateDestination(ParcelFinderDestination.PHOTO_SEARCH)
    }

    fun consumeSharedImageRequest(id: Long) {
        if (sharedImageRequest?.id == id) sharedImageRequest = null
    }

    fun markScreenshotPickerChosen() {
        persistScreenshotEntryMode(ScreenshotEntryMode.PICKER)
    }

    /** 仅在用户确认后写入目标列表；Shelf metadata does not change Camera identity. */
    fun addImportedTargets(candidates: List<PickupCodeCandidate>): ImportedTargetsResult {
        if (destination != ParcelFinderDestination.PHOTO_SEARCH) return ImportedTargetsResult(0, 0, 0)
        var updated = targets
        var added = 0
        var duplicates = 0
        var limitReached = 0
        var enriched = 0
        var shelfConflicts = 0
        candidates.distinct().forEach { candidate ->
            val (next, result) = SearchTargetList.add(updated, candidate.targetCode, candidate.shelfHint)
            when (result) {
                TargetAddResult.ADDED -> { updated = next; added++ }
                TargetAddResult.ENRICHED -> { updated = next; enriched++ }
                TargetAddResult.SHELF_CONFLICT -> { updated = next; shelfConflicts++ }
                TargetAddResult.DUPLICATE -> duplicates++
                TargetAddResult.LIMIT_REACHED -> limitReached++
                else -> Unit // Extraction is conservative; invalid codes cannot be imported.
            }
        }
        if (updated != targets) { targets = updated; saveTargets() }
        return ImportedTargetsResult(added, duplicates, limitReached, enriched, shelfConflicts)
    }

    /** 已确认的截图目标直接进入 Camera，不把 Home 中未提交的草稿意外加入列表。 */
    fun startCameraSearchFromImport(): Boolean {
        if (destination != ParcelFinderDestination.PHOTO_SEARCH || targets.isEmpty()) return false
        sharedImageRequest = null
        persistScreenshotEntryMode(ScreenshotEntryMode.PICKER)
        searchSessionId += 1L
        savedStateHandle[KEY_SEARCH_SESSION_ID] = searchSessionId
        feedback.resetForSession(searchSessionId, targets)
        persistFeedback()
        updateDestination(ParcelFinderDestination.SEARCH)
        return true
    }

    fun endPhotoSearching() {
        if (destination == ParcelFinderDestination.PHOTO_SEARCH) {
            sharedImageRequest = null
            persistScreenshotEntryMode(ScreenshotEntryMode.PICKER)
            updateDestination(ParcelFinderDestination.HOME)
        }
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
        savedStateHandle[KEY_TARGET_RECORDS] = ArrayList(targets.map(SearchTargetSavedStateCodec::encode))
    }

    private fun restoreTargets(): List<SearchTarget> {
        val records = savedStateHandle.get<Any>(KEY_TARGET_RECORDS) as? List<*>
        if (records != null) {
            val restored = records.filterIsInstance<String>()
                .mapNotNull(SearchTargetSavedStateCodec::decode)
                .distinctBy(SearchTarget::id).take(SearchTargetList.MAX_TARGETS)
            if (restored.isNotEmpty() || records.isEmpty()) return restored
        }
        // Upgrade the pre-12A primitive code list (or an in-memory legacy SearchTarget list).
        val saved = savedStateHandle.get<Any>(KEY_TARGET_CODES) as? List<*>
        if (saved != null) return saved.mapNotNull { item ->
            when (item) {
                is String -> SearchTargetList.add(emptyList(), item).first.firstOrNull()
                is SearchTarget -> SearchTargetSavedStateCodec.decode(SearchTargetSavedStateCodec.encode(item))
                else -> null
            }
        }.distinctBy(SearchTarget::id).take(SearchTargetList.MAX_TARGETS)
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

    private fun persistScreenshotEntryMode(value: ScreenshotEntryMode) {
        screenshotEntryMode = value
        savedStateHandle[KEY_SCREENSHOT_ENTRY_MODE] = value.name
    }

    private fun savedDestination(): ParcelFinderDestination = savedStateHandle.get<String>(KEY_DESTINATION)
        ?.let { name -> ParcelFinderDestination.entries.firstOrNull { it.name == name } }
        ?: ParcelFinderDestination.HOME

    private fun savedScreenshotEntryMode(): ScreenshotEntryMode =
        savedStateHandle.get<String>(KEY_SCREENSHOT_ENTRY_MODE)
            ?.let { name -> ScreenshotEntryMode.entries.firstOrNull { it.name == name } }
            ?: ScreenshotEntryMode.PICKER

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
        const val KEY_SCREENSHOT_ENTRY_MODE = "screenshot_entry_mode"
        const val KEY_PICKUP_CODE = "pickup_code"
        const val KEY_TARGET_CODES = "target_codes"
        const val KEY_TARGET_RECORDS = "target_records_v1"
        const val KEY_CAMERA_PERMISSION_REQUESTED = "camera_permission_requested"
        const val KEY_SEARCH_SESSION_ID = "search_session_id"
        const val KEY_FEEDBACK_SNAPSHOTS = "multi_target_feedback"
        const val KEY_FEEDBACK_SESSION_ID = "feedback_session_id"
        const val KEY_FEEDBACK_TARGET = "feedback_target"
        const val KEY_FEEDBACK_STATE = "feedback_state"
        const val KEY_FEEDBACK_UNTIL = "feedback_until"
    }
}
