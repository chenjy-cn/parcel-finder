package com.example.parcelfinder.domain.pickup

/** 第一版不允许重复码，规范化后的码同时是稳定 Target ID。 */
data class SearchTarget(val id: String, val code: String)

enum class TargetAddResult { ADDED, EMPTY, INVALID, DUPLICATE, LIMIT_REACHED }

object SearchTargetList {
    const val MAX_TARGETS = 20

    fun add(existing: List<SearchTarget>, rawCode: String): Pair<List<SearchTarget>, TargetAddResult> {
        val validation = PickupCodeRules.validate(rawCode)
        if (validation.normalizedCode.isEmpty()) return existing to TargetAddResult.EMPTY
        if (!validation.isValid) return existing to TargetAddResult.INVALID
        if (existing.any { it.id == validation.normalizedCode }) return existing to TargetAddResult.DUPLICATE
        if (existing.size >= MAX_TARGETS) return existing to TargetAddResult.LIMIT_REACHED
        val code = validation.normalizedCode
        return existing + SearchTarget(id = code, code = code) to TargetAddResult.ADDED
    }
}
