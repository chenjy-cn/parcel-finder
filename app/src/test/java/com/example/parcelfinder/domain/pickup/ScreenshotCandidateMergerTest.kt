package com.example.parcelfinder.domain.pickup

import com.example.parcelfinder.ocr.OcrResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotCandidateMergerTest {
    private val extractor = PickupCodeExtractor()
    private fun extract(text: String) = extractor.extract(OcrResult(text, emptyList(), 1))
    private fun sourced(text: String, source: ScreenshotRecognizerSource) =
        extract(text).map { SourcedPickupCodeCandidate(it, source) }

    @Test fun latinPossibleChineseHighBecomesOneHigh() {
        val latin = NoisyAlphanumericRecovery.possibleIn("3A302-40128")
            .map { SourcedPickupCodeCandidate(it, ScreenshotRecognizerSource.LATIN) }
        val chinese = sourced("A302-4012", ScreenshotRecognizerSource.CHINESE)
        val merged = ScreenshotCandidateMerger.mergeSourced(latin + chinese)
        assertEquals(1, merged.size)
        assertEquals("4012", merged.single().candidate.targetCode)
        assertEquals(ExtractionConfidence.HIGH, merged.single().candidate.confidence)
    }

    @Test fun sameFullCodePossibleToHighRetainsBothRecognizerSources() {
        val possible = PickupCodeCandidate("A302-4012", "4012", ExtractionConfidence.POSSIBLE,
            "A302", PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET)
        val merged = ScreenshotCandidateMerger.mergeSourced(listOf(
            SourcedPickupCodeCandidate(possible, ScreenshotRecognizerSource.LATIN),
            SourcedPickupCodeCandidate(extract("A302-4012").single(), ScreenshotRecognizerSource.CHINESE),
        ))
        assertEquals(ExtractionConfidence.HIGH, merged.single().candidate.confidence)
        assertEquals(setOf(ScreenshotRecognizerSource.LATIN, ScreenshotRecognizerSource.CHINESE),
            merged.single().sources)
    }

    @Test fun twoRecognizersFindingSameCodeDoNotDuplicateIt() {
        val merged = ScreenshotCandidateMerger.mergeSourced(
            sourced("F102-3103", ScreenshotRecognizerSource.LATIN) +
                sourced("F102-3103", ScreenshotRecognizerSource.CHINESE))
        assertEquals(1, merged.size)
        assertEquals(setOf(ScreenshotRecognizerSource.LATIN, ScreenshotRecognizerSource.CHINESE),
            merged.single().sources)
    }

    @Test fun complementaryRecognizersYieldFourTargets() {
        val merged = ScreenshotCandidateMerger.mergeSourced(
            sourced("F102-3103", ScreenshotRecognizerSource.LATIN) +
                sourced("A302-4012\nF203-4101\nE204-5009", ScreenshotRecognizerSource.CHINESE))
        assertEquals(listOf("3103", "4012", "4101", "5009"),
            merged.map { it.candidate.targetCode })
    }

    @Test fun completeAlphabeticShelfWinsAtEqualConfidence() {
        val merged = ScreenshotCandidateMerger.mergeSourced(
            sourced("1-7-0253", ScreenshotRecognizerSource.LATIN) +
                sourced("A1-7-0253", ScreenshotRecognizerSource.CHINESE))
        assertEquals(1, merged.size)
        assertEquals("A1-7", merged.single().candidate.shelfHint)
        assertEquals(setOf(ScreenshotRecognizerSource.CHINESE), merged.single().sources)
    }

    @Test fun parcelSuffixesAreNotCodesEvenWithChineseContext() {
        val sms = "包裹*0087 包裹*3476 包裹*4006 包裹*3088"
        assertTrue(extract(sms).isEmpty())
        assertTrue(ScreenshotCandidateMerger.mergeSourced(
            sourced(sms, ScreenshotRecognizerSource.LATIN) +
                sourced(sms, ScreenshotRecognizerSource.CHINESE)).isEmpty())
    }

    @Test fun phoneDateAndTimeAreNotCandidates() {
        val sms = "18:30\n2022-03-16\n15753161278"
        assertTrue(extract(sms).isEmpty())
    }

    @Test fun fullwidthChineseOcrLettersAndDigitsNormalize() {
        val candidate = extract("Ａ３０２－４０１２").single()
        assertEquals("A302", candidate.shelfHint)
        assertEquals("4012", candidate.targetCode)
        assertEquals(ExtractionConfidence.HIGH, candidate.confidence)
    }
}
