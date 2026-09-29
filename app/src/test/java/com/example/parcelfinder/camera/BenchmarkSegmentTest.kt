package com.example.parcelfinder.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkSegmentTest {
    @Test
    fun newSegmentUsesItsOwnCounterBaselineAndSamples() {
        val baseline = counters(received = 100, succeeded = 20, skippedInterval = 70)
        val first = BenchmarkSegment("first", 300, BenchmarkTestType.STATIC, 1_000_000_000, baseline)
        first.record(detection(frameReceived = 1_100_000_000, finished = 1_160_000_000, matched = true))
        first.recordVisibleBoxAge(1_100_000_000, 1_300_000_000)
        val firstSummary = first.summary(counters(130, 21, 90), 2_000_000_000)

        val second = BenchmarkSegment(
            "second", 200, BenchmarkTestType.MOVING, 3_000_000_000,
            counters(130, 21, 90),
        )
        second.record(detection(frameReceived = 2_900_000_000, finished = 3_010_000_000, matched = true))
        second.record(detection(frameReceived = 3_100_000_000, finished = 3_130_000_000, matched = false))
        val secondSummary = second.summary(counters(140, 22, 95), 4_000_000_000)

        assertEquals(1L, firstSummary.matchCount)
        assertEquals(200.0, firstSummary.visibleBoxAge!!.median, 0.01)
        assertEquals(10L, secondSummary.framesReceived)
        assertEquals(5L, secondSummary.intervalSkipped)
        assertEquals(1L, secondSummary.ocrProcessed)
        assertEquals(0L, secondSummary.matchCount)
        assertEquals(1L, secondSummary.noMatchCount)
        assertNull(secondSummary.visibleBoxAge)
        assertNull(secondSummary.publishBoxAge)
    }

    @Test
    fun publishAgeOnlyIncludesActuallyPublishedMatchingBoxes() {
        val segment = BenchmarkSegment("box", 200, BenchmarkTestType.STATIC, 1_000_000_000, counters())
        segment.record(detection(1_100_000_000, 1_130_000_000, matched = true, published = 1_150_000_000))
        segment.record(detection(1_300_000_000, 1_330_000_000, matched = false))
        segment.recordVisibleBoxAge(1_100_000_000, 1_250_000_000)

        val summary = segment.summary(counters(received = 3, succeeded = 2), 2_000_000_000)
        assertEquals(2L, summary.ocrProcessed)
        assertEquals(1L, summary.matchCount)
        assertEquals(1L, summary.noMatchCount)
        assertEquals(50.0, summary.publishBoxAge!!.median, 0.01)
        assertEquals(150.0, summary.visibleBoxAge!!.median, 0.01)
    }

    @Test
    fun scenarioAndTargetStayInMemoryButTargetIsExcludedFromLogSummary() {
        val segment = BenchmarkSegment(
            id = "distance-1",
            intervalMs = 150,
            type = BenchmarkTestType.STATIC,
            startElapsedNanos = 1_000_000_000,
            startingCounters = counters(),
            scenario = BenchmarkScenario.DISTANCE,
            target = "private-test-target",
        )
        segment.record(detection(1_100_000_000, 1_140_000_000, matched = true))

        val summary = segment.summary(counters(received = 1, succeeded = 1), 2_000_000_000)
        assertEquals(BenchmarkScenario.DISTANCE, summary.scenario)
        assertEquals("private-test-target", summary.target)
        assertEquals(1L, summary.matchCount)
        assertTrue(summary.toLogString().contains("scenario=DISTANCE"))
        assertFalse(summary.toLogString().contains("private-test-target"))
    }

    @Test
    fun requiredRealWorldScenarioLabelsAreAvailable() {
        val names = BenchmarkScenario.entries.map { it.name }.toSet()
        assertTrue(
            names.containsAll(
                setOf(
                    "BASELINE", "DISTANCE", "ANGLE", "SMALL_TEXT", "LOW_LIGHT",
                    "GLARE", "MOTION", "MULTI_LABEL", "CLUTTER", "NEGATIVE_BOUNDARY",
                ),
            ),
        )
    }

    @Test
    fun denseShelfScenarioMetadataIsFixed() {
        assertEquals(DenseShelfFixtureSpec(5, 15), BenchmarkScenario.DENSE_A_5_TARGETS.denseShelfSpec())
        assertEquals(DenseShelfFixtureSpec(10, 30), BenchmarkScenario.DENSE_B_10_TARGETS.denseShelfSpec())
        assertEquals(DenseShelfFixtureSpec(20, 50), BenchmarkScenario.DENSE_C_20_TARGETS.denseShelfSpec())
        assertEquals(DenseShelfFixtureSpec(20, 30), BenchmarkScenario.DENSE_D_NEGATIVE.denseShelfSpec())
    }

    @Test
    fun denseSegmentCountsUniqueTargetsAndMatchingTimeWithoutLoggingCodes() {
        val startRuntime = BenchmarkRuntimeInfo("AUTO", 1, AnalysisDimensions(3840, 2160), 3)
        val segment = BenchmarkSegment(
            id = "dense-a", intervalMs = 150, type = BenchmarkTestType.STATIC,
            startElapsedNanos = 1_000_000_000, startingCounters = counters(),
            scenario = BenchmarkScenario.DENSE_A_5_TARGETS,
            target = "private-test-target", targetCount = 5, runtimeAtStart = startRuntime,
        )
        segment.record(detection(1_100_000_000, 1_140_000_000, matched = true).copy(
            matchingProcessingTimeNanos = 250_000,
            matchedTargetIndices = setOf(0, 2),
        ))
        segment.record(detection(1_300_000_000, 1_350_000_000, matched = true).copy(
            matchingProcessingTimeNanos = 450_000,
            matchedTargetIndices = setOf(2, 4),
        ))
        segment.updateRuntime(startRuntime.copy(tier = 2, cameraErrorEvents = 5))
        val summary = segment.summary(counters(received = 3, succeeded = 2), 2_000_000_000)
        assertEquals(5, summary.targetCount)
        assertEquals(15, summary.visibleLabelCount)
        assertEquals(3, summary.uniqueTargetsFound)
        assertEquals(350.0, summary.matchingProcessingMicros!!.median, 0.01)
        assertEquals(450L, summary.matchingProcessingMicros!!.p90)
        assertEquals(2L, summary.cameraErrorEvents)
        assertEquals(2, summary.runtimeEnd.tier)
        assertTrue(summary.toLogString().contains("uniqueTargets=3"))
        assertFalse(summary.toLogString().contains("private-test-target"))
    }

    @Test
    fun negativeFixtureHasNoFakeMatchesOrBoxAges() {
        val segment = BenchmarkSegment(
            id = "dense-d", intervalMs = 150, type = BenchmarkTestType.STATIC,
            startElapsedNanos = 1_000_000_000, startingCounters = counters(),
            scenario = BenchmarkScenario.DENSE_D_NEGATIVE, targetCount = 20,
        )
        segment.record(detection(1_100_000_000, 1_150_000_000, matched = false).copy(
            matchingProcessingTimeNanos = 300_000,
        ))
        val summary = segment.summary(counters(received = 1, succeeded = 1), 2_000_000_000)
        assertEquals(0, summary.uniqueTargetsFound)
        assertEquals(0L, summary.matchCount)
        assertEquals(1L, summary.noMatchCount)
        assertNull(summary.publishBoxAge)
        assertNull(summary.visibleBoxAge)
    }

    private fun detection(
        frameReceived: Long,
        finished: Long,
        matched: Boolean,
        published: Long? = null,
    ) = DetectionSample(
        frameSequence = 1,
        cameraTimestampNanos = 0,
        frameReceivedElapsedNanos = frameReceived,
        ocrStartedElapsedNanos = frameReceived,
        ocrFinishedElapsedNanos = finished,
        ocrProcessingTimeMs = (finished - frameReceived) / 1_000_000,
        matchFinishedElapsedNanos = finished,
        mappingFinishedElapsedNanos = finished,
        boxPublishedElapsedNanos = published,
        isMatch = matched,
    )

    private fun counters(
        received: Long = 0,
        succeeded: Long = 0,
        skippedInterval: Long = 0,
    ) = FrameCounters(
        received = received,
        started = succeeded,
        succeeded = succeeded,
        failed = 0,
        skippedInterval = skippedInterval,
        skippedBusy = 0,
        missingImage = 0,
    )
}
