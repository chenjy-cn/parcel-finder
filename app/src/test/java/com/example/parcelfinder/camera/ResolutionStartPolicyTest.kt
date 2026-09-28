package com.example.parcelfinder.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionStartPolicyTest {
    private val tiers = listOf(
        AnalysisDimensions(4096, 3072),
        AnalysisDimensions(3264, 2448),
        AnalysisDimensions(1920, 1080),
    )

    @Test
    fun firstSessionStartsHighest() {
        assertEquals(0, ResolutionStartPolicy.choose(tiers, null, 0L, 100L).tier)
    }

    @Test
    fun recentLastKnownGoodAvoidsRepeatedOverload() {
        val decision = ResolutionStartPolicy.choose(
            tiers, tiers[2], lastProbeWallMs = 1_000L, nowWallMs = 2_000L,
        )
        assertEquals(2, decision.tier)
        assertFalse(decision.probingHigherTier)
    }

    @Test
    fun laterSessionRetriesOnlyOneHigherTier() {
        val decision = ResolutionStartPolicy.choose(
            tiers, tiers[2], lastProbeWallMs = 1_000L,
            nowWallMs = 1_000L + ResolutionStartPolicy.HIGHER_TIER_RETRY_MS,
        )
        assertEquals(1, decision.tier)
        assertTrue(decision.probingHigherTier)
    }

    @Test
    fun invalidSavedSizeNeverBypassesCurrentCapabilities() {
        val decision = ResolutionStartPolicy.choose(
            tiers, AnalysisDimensions(1000, 1000), 0L, Long.MAX_VALUE,
        )
        assertEquals(0, decision.tier)
    }
}
