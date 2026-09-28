package com.example.parcelfinder.domain.pickup

import com.example.parcelfinder.ocr.OcrResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTargetMatcherTest {
    private val matcher = PickupCodeMatcher()
    private val targets = listOf("2432", "5821", "7356")

    private fun matched(text: String): Set<String> = matcher.matchAll(
        targets,
        OcrResult(text, emptyList(), 1L),
    ).matches.mapTo(mutableSetOf()) { it.targetCode }

    @Test fun singleTargetRemainsCompatible() {
        val result = matcher.matchAll(listOf("2432"), OcrResult("2432", emptyList(), 1L))
        assertEquals(listOf("2432"), result.matches.map { it.targetCode })
    }

    @Test fun oneTwoAndThreeTargetsCanMatchInOneOcrResult() {
        assertEquals(setOf("2432"), matched("2432"))
        assertEquals(setOf("2432", "7356"), matched("2432\n7356"))
        assertEquals(targets.toSet(), matched("2432\n5821\n7356"))
    }

    @Test fun boundaryAndFullCodeRulesRemain() {
        assertEquals(emptySet<String>(), matched("12432\n58210\n124321\n24321"))
        assertEquals(setOf("2432", "5821"), matched("8-5-2432\n9-2-5821"))
    }

    @Test fun matcherReportsSingleBatchTimeForTwentyTargets() {
        val codes = (1000 until 1020).map(Int::toString)
        val result = matcher.matchAll(codes, OcrResult("1001 1019", emptyList(), 1L))
        assertEquals(setOf("1001", "1019"), result.matches.map { it.targetCode }.toSet())
        assertTrue(result.matchingProcessingTimeNanos >= 0L)
    }

    @Test fun normalizedDuplicateInputsProduceOneMatch() {
        val result = matcher.matchAll(listOf(" 2432 ", "2432"), OcrResult("2432", emptyList(), 1L))
        assertEquals(1, result.matches.size)
    }
}
