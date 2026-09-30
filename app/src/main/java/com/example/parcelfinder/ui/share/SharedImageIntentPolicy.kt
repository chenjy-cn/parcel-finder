package com.example.parcelfinder.ui.share

import java.util.Locale

/** Only caller-granted content images can enter Screenshot Import. */
internal enum class SharedImageIntentDecision { IGNORE, REJECT, TOO_MANY, ACCEPT }
internal data class SharedImageSelection(
    val decision: SharedImageIntentDecision,
    val uriStrings: List<String> = emptyList(),
)

internal object SharedImageIntentPolicy {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"
    const val MAX_IMAGES = 10

    fun select(
        action: String?,
        mimeType: String?,
        streamUris: List<String>,
        clipUris: List<String>,
    ): SharedImageSelection {
        if (action != ACTION_SEND && action != ACTION_SEND_MULTIPLE)
            return SharedImageSelection(SharedImageIntentDecision.IGNORE)
        val normalizedMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        if (!normalizedMime.startsWith("image/") || normalizedMime.length <= "image/".length)
            return SharedImageSelection(SharedImageIntentDecision.REJECT)
        // ClipData may mirror EXTRA_STREAM or supply additional items; count unique images once.
        val uris = (streamUris + clipUris).distinct()
        if (uris.size > MAX_IMAGES) return SharedImageSelection(SharedImageIntentDecision.TOO_MANY)
        if (uris.isEmpty() || (action == ACTION_SEND && uris.size != 1) ||
            uris.any { !it.startsWith("content://", ignoreCase = true) })
            return SharedImageSelection(SharedImageIntentDecision.REJECT)
        return SharedImageSelection(SharedImageIntentDecision.ACCEPT, uris)
    }
}

/** The same Intent object cannot start a second import; a new share may reuse the same Uri. */
internal class SharedImageIntentDeliveryGate {
    private var lastDelivery: Any? = null

    fun consume(delivery: Any, markedConsumed: Boolean): Boolean {
        if (markedConsumed || delivery === lastDelivery) return false
        lastDelivery = delivery
        return true
    }
}
