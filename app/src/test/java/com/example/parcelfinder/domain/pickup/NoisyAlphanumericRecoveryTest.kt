package com.example.parcelfinder.domain.pickup

import com.example.parcelfinder.ocr.OcrResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoisyAlphanumericRecoveryTest {
    private val extractor = PickupCodeExtractor()
    private fun extract(text: String) = extractor.extract(OcrResult(text, emptyList(), 1))

    @Test fun bothEdgeDigitsYieldPossibleOnly() {
        assertTrue(extract("3A302-40128").isEmpty())
        assertEquals(
            PickupCodeCandidate("A302-4012", "4012", ExtractionConfidence.POSSIBLE,
                "A302", PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET),
            NoisyAlphanumericRecovery.possibleIn("3A302-40128").single(),
        )
    }

    @Test fun cleanSecondPassIsHigh() {
        val secondPass = extract("A302-4012").single()
        assertEquals("4012", secondPass.targetCode)
        assertEquals(ExtractionConfidence.HIGH, secondPass.confidence)
    }

    @Test fun otherNoisyShelfYieldsPossible() {
        val candidate = NoisyAlphanumericRecovery.possibleIn("3F102-31038").single()
        assertEquals("F102", candidate.shelfHint)
        assertEquals("3103", candidate.targetCode)
        assertEquals(ExtractionConfidence.POSSIBLE, candidate.confidence)
    }

    @Test fun longDigitsHaveNoFallback() = assertTrue(NoisyAlphanumericRecovery.possibleIn("1234567890").isEmpty())
    @Test fun longAlphanumericWithoutSeparatorHasNoFallback() =
        assertTrue(NoisyAlphanumericRecovery.possibleIn("ABC123456789").isEmpty())

    @Test fun extraDigitAfterTargetNeverBecomesHigh() {
        assertTrue(extract("F102-31034").isEmpty())
        assertEquals(ExtractionConfidence.POSSIBLE,
            NoisyAlphanumericRecovery.possibleIn("F102-31034").single().confidence)
    }

    @Test fun leadingOcrDigitWithoutTrailingNoiseIsPossibleOnly() {
        assertTrue(extract("3A302-4012").isEmpty())
        assertEquals("4012", NoisyAlphanumericRecovery.possibleIn("3A302-4012").single().targetCode)
    }

    @Test fun possibleThenHighUpgradesOneTarget() {
        val possible = NoisyAlphanumericRecovery.possibleIn("3A302-40128")
        val high = extract("A302-4012")
        val merged = ScreenshotCandidateMerger.merge(possible, high)
        assertEquals(1, merged.size)
        assertEquals(ExtractionConfidence.HIGH, merged.single().confidence)
    }

    @Test fun existingHighTargetSurvivesAnotherRecoveredTarget() {
        val pass1 = extract("4-3-6011")
        val pass2 = extract("A302-4012")
        assertEquals(listOf("6011", "4012"),
            ScreenshotCandidateMerger.merge(pass1, pass2).map { it.targetCode })
    }

    @Test fun cleanCodeDoesNotGetDowngradedByFallback() {
        val high = extract("A302-4012")
        val possible = NoisyAlphanumericRecovery.possibleIn("3A302-40128")
        assertEquals(ExtractionConfidence.HIGH,
            ScreenshotCandidateMerger.merge(high, possible).single().confidence)
    }
}
