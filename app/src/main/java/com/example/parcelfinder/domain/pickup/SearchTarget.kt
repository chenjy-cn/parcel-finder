package com.example.parcelfinder.domain.pickup

import java.util.Locale

/** Camera identity remains the normalized code; Shelf is optional user-facing metadata only. */
data class SearchTarget(
    val id: String,
    val code: String,
    val shelfHint: String? = null,
    val hasShelfConflict: Boolean = false,
) {
    val displayLabel: String
        get() = buildString {
            if (shelfHint != null) append(shelfHint).append(" · ")
            append(code)
            if (hasShelfConflict) append(" ⚠ Shelf conflict")
        }
}

enum class TargetAddResult { ADDED, ENRICHED, SHELF_CONFLICT, EMPTY, INVALID, DUPLICATE, LIMIT_REACHED }

/** Limit persisted Shelf metadata to the short alphanumeric/hyphen forms the extractor emits. */
internal object ShelfHintPolicy {
    private val valid = Regex("[A-Z0-9]{1,8}(?:-[A-Z0-9]{1,4})?")

    fun normalize(raw: String?): String? = raw?.trim()?.uppercase(Locale.ROOT)?.takeIf(valid::matches)
}

object SearchTargetList {
    const val MAX_TARGETS = 20

    fun add(
        existing: List<SearchTarget>,
        rawCode: String,
        rawShelfHint: String? = null,
    ): Pair<List<SearchTarget>, TargetAddResult> {
        val validation = PickupCodeRules.validate(rawCode)
        if (validation.normalizedCode.isEmpty()) return existing to TargetAddResult.EMPTY
        if (!validation.isValid) return existing to TargetAddResult.INVALID
        val code = validation.normalizedCode
        val shelfHint = ShelfHintPolicy.normalize(rawShelfHint)
        val index = existing.indexOfFirst { it.id == code }
        if (index >= 0) {
            val current = existing[index]
            if (shelfHint == null || shelfHint == current.shelfHint)
                return existing to TargetAddResult.DUPLICATE
            val updated = if (current.shelfHint == null) current.copy(shelfHint = shelfHint)
                else current.copy(hasShelfConflict = true)
            val result = if (current.shelfHint == null) TargetAddResult.ENRICHED
                else TargetAddResult.SHELF_CONFLICT
            return existing.toMutableList().apply { this[index] = updated } to result
        }
        if (existing.size >= MAX_TARGETS) return existing to TargetAddResult.LIMIT_REACHED
        return existing + SearchTarget(id = code, code = code, shelfHint = shelfHint) to TargetAddResult.ADDED
    }
}

/** Versioned primitive SavedState record; no OCR text, image URI or full SMS is stored. */
internal object SearchTargetSavedStateCodec {
    fun encode(target: SearchTarget): String =
        "1|${target.code}|${target.shelfHint.orEmpty()}|${if (target.hasShelfConflict) 1 else 0}"

    fun decode(record: String): SearchTarget? {
        val parts = record.split('|')
        if (parts.size != 4 || parts[0] != "1") return null
        val (targets, result) = SearchTargetList.add(emptyList(), parts[1], parts[2])
        if (result != TargetAddResult.ADDED) return null
        if (parts[2].isNotEmpty() && targets.single().shelfHint == null) return null
        if (parts[3] != "0" && parts[3] != "1") return null
        return targets.single().copy(hasShelfConflict = parts[3] == "1" && parts[2].isNotEmpty())
    }
}
