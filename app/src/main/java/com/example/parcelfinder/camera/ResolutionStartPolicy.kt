package com.example.parcelfinder.camera

data class StartTierDecision(val tier: Int, val probingHigherTier: Boolean)

/** 新 Search Session 从已验证的档位启动；定期只向上探一档。 */
object ResolutionStartPolicy {
    const val HIGHER_TIER_RETRY_MS = 24L * 60 * 60 * 1_000

    fun choose(
        candidates: List<AnalysisDimensions>,
        lastKnownGood: AnalysisDimensions?,
        lastProbeWallMs: Long,
        nowWallMs: Long,
    ): StartTierDecision {
        val stableTier = candidates.indexOf(lastKnownGood)
        if (stableTier <= 0) return StartTierDecision(tier = 0, probingHigherTier = false)
        val shouldProbe = nowWallMs - lastProbeWallMs >= HIGHER_TIER_RETRY_MS
        return if (shouldProbe) {
            StartTierDecision(tier = stableTier - 1, probingHigherTier = true)
        } else {
            StartTierDecision(tier = stableTier, probingHigherTier = false)
        }
    }
}
