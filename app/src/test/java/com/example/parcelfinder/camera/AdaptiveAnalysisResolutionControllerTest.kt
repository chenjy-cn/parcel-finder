package com.example.parcelfinder.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveAnalysisResolutionControllerTest {
    private val tiers = listOf(
        AnalysisDimensions(4096, 3072),
        AnalysisDimensions(3840, 2160),
        AnalysisDimensions(1920, 1080),
    )

    @Test
    fun successfulHighestBindKeepsHighestTier() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)
        controller.onBindSucceeded()

        assertEquals(0, controller.currentTier)
        assertFalse(controller.evaluate(healthyWindow(), 5_000L))
        assertEquals(ResolutionState.STABLE, controller.state)
        assertEquals(0, controller.currentTier)
    }

    @Test
    fun failedBindFallsBackExactlyOneTierAtATime() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)

        assertTrue(controller.onBindFailure())
        assertEquals(1, controller.currentTier)
        assertTrue(controller.onBindFailure())
        assertEquals(2, controller.currentTier)
        assertFalse(controller.onBindFailure())
        assertEquals(2, controller.currentTier)
    }

    @Test
    fun oneSlowOcrDoesNotDowngrade() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)
        val window = healthyWindow().copy(ocrProcessingTimesMs = listOf(40L, 50L, 60L, 1_500L))

        assertFalse(controller.evaluate(window, 5_000L))
        assertEquals(0, controller.currentTier)
    }

    @Test
    fun sustainedOverloadDowngradesOneTier() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)

        assertFalse(controller.evaluate(overloadedWindow(), 5_000L))
        assertTrue(controller.evaluate(overloadedWindow(), 10_000L))
        assertEquals(1, controller.currentTier)
        assertEquals(ResolutionState.DOWNGRADING, controller.state)
    }

    @Test
    fun cooldownPreventsImmediateSecondDowngrade() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)
        controller.evaluate(overloadedWindow(), 5_000L)
        controller.evaluate(overloadedWindow(), 10_000L)
        controller.onBindSucceeded()

        assertFalse(controller.evaluate(overloadedWindow(), 15_000L))
        assertFalse(controller.evaluate(overloadedWindow(), 20_000L))
        assertEquals(1, controller.currentTier)
        assertTrue(controller.evaluate(overloadedWindow(), 25_000L))
        assertEquals(2, controller.currentTier)
    }

    @Test
    fun healthyWindowsNeverUpgradeDuringSameSession() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)
        controller.evaluate(overloadedWindow(), 5_000L)
        controller.evaluate(overloadedWindow(), 10_000L)
        controller.onBindSucceeded()

        assertFalse(controller.evaluate(healthyWindow(), 15_000L))
        assertFalse(controller.evaluate(healthyWindow(), 20_000L))
        assertEquals(1, controller.currentTier)
        assertEquals(2, controller.consecutiveStableWindows)
    }

    @Test
    fun aNewSessionCanReevaluateHigherTier() {
        val previous = AdaptiveAnalysisResolutionController(tiers, initialTier = 1)
        previous.onBindSucceeded()
        val newSession = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)

        assertEquals(1, previous.currentTier)
        assertEquals(0, newSession.currentTier)
    }

    @Test
    fun deviceWithOnlyLowResolutionStillBindsItsCandidate() {
        val controller = AdaptiveAnalysisResolutionController(
            listOf(AnalysisDimensions(640, 480)),
            initialTier = 0,
        )
        controller.onBindSucceeded()

        assertEquals(AnalysisDimensions(640, 480), controller.requestedSize())
        assertFalse(controller.onBindFailure())
    }

    @Test
    fun forceTierDisablesAutomaticDowngrade() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)
        controller.setMode(AnalysisResolutionMode.ForceTier(1))

        assertFalse(controller.evaluate(overloadedWindow(), 5_000L))
        assertFalse(controller.evaluate(overloadedWindow(), 10_000L))
        assertEquals(1, controller.currentTier)
    }

    @Test
    fun unsupportedForcedTierReportsItsFallbackTier() {
        val controller = AdaptiveAnalysisResolutionController(tiers, initialTier = 0)
        controller.setMode(AnalysisResolutionMode.ForceTier(0))

        assertTrue(controller.onBindFailure())
        assertEquals(AnalysisResolutionMode.ForceTier(1), controller.mode)
        assertEquals(1, controller.currentTier)
    }

    @Test
    fun performanceWindowComputesPercentilesAndBusyRatio() {
        val window = ResolutionPerformanceWindow(
            durationMs = 5_000L,
            framesReceived = 100L,
            ocrProcessed = 15L,
            ocrFailures = 0L,
            busySkipped = 70L,
            intervalSkipped = 15L,
            ocrProcessingTimesMs = listOf(100, 20, 40, 80, 60),
        )

        assertEquals(60L, window.medianMs)
        assertEquals(100L, window.p90Ms)
        assertEquals(3.0, window.ocrRate, 0.001)
        assertEquals(0.70, window.busyRatio, 0.001)
    }

    private fun healthyWindow() = ResolutionPerformanceWindow(
        durationMs = 5_000L,
        framesReceived = 150L,
        ocrProcessed = 15L,
        ocrFailures = 0L,
        busySkipped = 100L,
        intervalSkipped = 35L,
        ocrProcessingTimesMs = List(15) { 250L },
    )

    private fun overloadedWindow() = ResolutionPerformanceWindow(
        durationMs = 5_000L,
        framesReceived = 100L,
        ocrProcessed = 2L,
        ocrFailures = 0L,
        busySkipped = 95L,
        intervalSkipped = 3L,
        ocrProcessingTimesMs = listOf(1_300L, 1_500L),
    )
}
