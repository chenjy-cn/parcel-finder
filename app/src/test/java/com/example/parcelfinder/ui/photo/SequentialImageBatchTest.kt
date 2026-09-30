package com.example.parcelfinder.ui.photo

import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SequentialImageBatchTest {
    @Test fun fiveImagesRunInOrderAndEachStartsAfterPreviousFinishes() = runBlocking {
        val events = mutableListOf<String>()
        var time = 0L
        val outcome = SequentialImageBatch<Int, Int> { time }.run(
            (1..5).toList(),
            onStart = { index, total -> events += "start$index/$total" },
            process = { image -> events += "done$image"; time += 10; image },
        )
        assertEquals((1..5).flatMap { listOf("start$it/5", "done$it") }, events)
        assertEquals(5, outcome.successes.size)
        assertEquals(listOf(10L, 10L, 10L, 10L, 10L), outcome.perImageMs)
        assertEquals(50L, outcome.totalMs)
    }

    @Test fun partialFailureContinuesAndAllFailureIsRepresented() = runBlocking {
        val processor = SequentialImageBatch<Int, Int> { 0L }
        val partial = processor.run(listOf(1, 2, 3), { _, _ -> }) { image ->
            if (image == 2) error("decode failed") else image
        }
        assertEquals(listOf(1, 3), partial.successes.map { it.second })
        assertEquals(1, partial.failedCount)
        val all = processor.run(listOf(1, 2), { _, _ -> }) { error("unreadable") }
        assertTrue(all.successes.isEmpty())
        assertEquals(2, all.failedCount)
    }

    @Test fun globalMergeDeduplicatesAndHighBeatsPossible() {
        val possible = PickupCodeCandidate("4-3-6011", "6011", ExtractionConfidence.POSSIBLE)
        val high = possible.copy(confidence = ExtractionConfidence.HIGH)
        val second = PickupCodeCandidate("10-6-7252", "7252")
        val merged = mergeBatchCandidates(listOf(listOf(possible), listOf(high, second), listOf(second)))
        assertEquals(listOf("6011", "7252"), merged.map { it.targetCode })
        assertEquals(ExtractionConfidence.HIGH, merged.first().confidence)
    }
}
