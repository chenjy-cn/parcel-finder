package com.example.parcelfinder.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkResultHistoryTest {
    @Test fun stoppedSegmentIsSavedWithAggregateMetrics() {
        val storage = MemoryStorage()
        val history = BenchmarkResultHistory(storage)
        val saved = history.append(summary(1), timestampEpochMs = 1_700_000_000_000L)

        assertEquals(1, saved.size)
        assertEquals(BenchmarkScenario.REAL_BASELINE, saved.first().scenario)
        assertEquals(2, saved.first().targetCount)
        assertEquals(1_700_000_000_000L, saved.first().timestampEpochMs)
        assertEquals(1, saved.first().uniqueTargetsFound)
        assertEquals(51.0, saved.first().ocrP50Ms!!, 0.01)
        assertEquals(310.0, saved.first().matcherP50Us!!, 0.01)
        assertEquals("AUTO", saved.first().resolutionMode)
        assertEquals(3840, saved.first().analysisWidth)
        assertEquals(2L, saved.first().cameraErrors)
    }

    @Test fun historyKeepsOnlyNewestTwentyAndDropsOldest() {
        val storage = MemoryStorage()
        val history = BenchmarkResultHistory(storage)
        repeat(23) { history.append(summary(it.toLong()), it.toLong()) }

        val recent = history.recent()
        assertEquals(20, recent.size)
        assertEquals(22L, recent.first().timestampEpochMs)
        assertEquals(3L, recent.last().timestampEpochMs)
        assertFalse(recent.any { it.timestampEpochMs == 0L })
    }

    @Test fun newRepositoryInstanceRestoresPersistedEntries() {
        val storage = MemoryStorage()
        BenchmarkResultHistory(storage).append(summary(5), 12345L)

        val afterRestart = BenchmarkResultHistory(storage).recent()
        assertEquals(1, afterRestart.size)
        assertEquals(12345L, afterRestart.first().timestampEpochMs)
        assertEquals(BenchmarkScenario.REAL_BASELINE, afterRestart.first().scenario)
    }

    @Test fun serializationNeverContainsTargetOcrTextOrCameraImage() {
        val storage = MemoryStorage()
        val summary = summary(7).copy(
            id = "PRIVATE_OCR_TEXT_CAMERA_IMAGE",
            target = "PRIVATE_TARGET_CODE_TRACKING_NUMBER",
        )
        BenchmarkResultHistory(storage).append(summary, 777L)

        val serialized = storage.read().orEmpty()
        assertFalse(serialized.contains("PRIVATE"))
        assertFalse(serialized.contains("TARGET_CODE"))
        assertFalse(serialized.contains("OCR_TEXT"))
        assertFalse(serialized.contains("CAMERA_IMAGE"))
        assertTrue(serialized.contains("REAL_BASELINE"))
        assertEquals(22, serialized.split('|').size)
    }

    @Test fun malformedStorageIsIgnoredWithoutBreakingNextSegment() {
        val storage = MemoryStorage("invalid personal content")
        assertTrue(BenchmarkResultHistory(storage).recent().isEmpty())
        assertEquals(1, BenchmarkResultHistory(storage).append(summary(9), 9L).size)
    }

    private fun summary(index: Long): BenchmarkSegmentSummary {
        val baseline = FrameCounters(0, 0, 0, 0, 0, 0, 0)
        val segment = BenchmarkSegment(
            id = "untrusted-$index",
            intervalMs = 150,
            type = BenchmarkTestType.STATIC,
            startElapsedNanos = 1_000_000_000L + index,
            startingCounters = baseline,
            scenario = BenchmarkScenario.REAL_BASELINE,
            target = "PRIVATE_TARGET_CODE",
            targetCount = 2,
            runtimeAtStart = BenchmarkRuntimeInfo("AUTO", 1, AnalysisDimensions(3840, 2160), 0),
        )
        segment.record(
            DetectionSample(
                frameSequence = 1,
                cameraTimestampNanos = 0,
                frameReceivedElapsedNanos = 1_100_000_000L + index,
                ocrStartedElapsedNanos = 1_100_000_000L + index,
                ocrFinishedElapsedNanos = 1_151_000_000L + index,
                ocrProcessingTimeMs = 51,
                matchFinishedElapsedNanos = 1_152_000_000L + index,
                mappingFinishedElapsedNanos = 1_153_000_000L + index,
                boxPublishedElapsedNanos = null,
                isMatch = true,
                matchingProcessingTimeNanos = 310_000,
                matchedTargetIndices = setOf(0),
            ),
        )
        segment.updateRuntime(BenchmarkRuntimeInfo("AUTO", 1, AnalysisDimensions(3840, 2160), 2))
        return segment.summary(FrameCounters(1, 1, 1, 0, 0, 0, 0), 2_000_000_000L + index)
    }

    private class MemoryStorage(private var value: String? = null) : BenchmarkHistoryStorage {
        override fun read(): String? = value
        override fun write(serialized: String) { value = serialized }
    }
}
