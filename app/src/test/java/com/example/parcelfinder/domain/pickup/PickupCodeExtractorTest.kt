package com.example.parcelfinder.domain.pickup

import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrTextBlock
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ocr.OcrTextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickupCodeExtractorTest {
    private val extractor = PickupCodeExtractor()
    private fun extract(text: String) = extractor.extract(OcrResult(text, emptyList(), 1))

    @Test fun alphanumericThreePartKeepsLeadingZeroAndShelf() {
        val candidate = extract("A1-7-0253").single()
        assertEquals("0253", candidate.targetCode)
        assertEquals("A1-7", candidate.shelfHint)
        assertEquals("A1-7-0253", candidate.fullCode)
        assertEquals(PickupCodeFormatFamily.ALPHANUMERIC_THREE_PART, candidate.formatFamily)
        assertEquals(ExtractionConfidence.HIGH, candidate.confidence)
    }
    @Test fun lostAlphabeticPrefixDoesNotGetInvented() {
        val candidate = extract("1-7-0253").single()
        assertEquals("0253", candidate.targetCode)
        assertEquals("1-7", candidate.shelfHint)
        assertEquals(PickupCodeFormatFamily.NUMERIC_THREE_PART, candidate.formatFamily)
        assertEquals(ExtractionConfidence.HIGH, candidate.confidence)
    }
    @Test fun a302ShelfPlusTarget() = assertShelfTarget("A302-4012", "A302", "4012")
    @Test fun f102ShelfPlusTarget() = assertShelfTarget("F102-3103", "F102", "3103")
    @Test fun e204ShelfPlusTarget() = assertShelfTarget("E204-5009", "E204", "5009")
    @Test fun f203ShelfPlusTarget() = assertShelfTarget("F203-4101", "F203", "4101")
    @Test fun mixedLetterDigitShelfPlusTarget() = assertShelfTarget("AB12-3103", "AB12", "3103")
    @Test fun mixedLetterDigitThreePart() {
        val candidate = extract("A2B-7-0253").single()
        assertEquals("0253", candidate.targetCode)
        assertEquals("A2B-7", candidate.shelfHint)
        assertEquals(PickupCodeFormatFamily.ALPHANUMERIC_THREE_PART, candidate.formatFamily)
    }
    @Test fun alphabeticShelfWithTrailingOcrLetters() = assertShelfTarget("F102-3103ABC", "F102", "3103")
    @Test fun alphabeticShelfWithTrailingChinese() = assertShelfTarget("取件码F102-3103到店", "F102", "3103")
    @Test fun fifthDigitCannotBeTruncatedForAlphabeticShelf() = assertTrue(extract("F102-31034").isEmpty())
    @Test fun ordinaryFourDigitsDoNotBecomeCandidate() = assertTrue(extract("3103").isEmpty())
    @Test fun purelyNumericTwoPartIsNotHighOrImported() = assertTrue(extract("102-3103").isEmpty())
    @Test fun multipleFormatFamiliesInOneScreenshot() {
        val candidates = extract("4-3-6011\n10-6-7252\nF102-3103\nE204-5009")
        assertEquals(listOf("6011", "7252", "3103", "5009"), candidates.map { it.targetCode })
        assertEquals(listOf("4-3", "10-6", "F102", "E204"), candidates.map { it.shelfHint })
    }
    @Test fun duplicateTargetAcrossFormatFamiliesIsOneCandidate() = assertEquals(
        1, extract("4-3-6011\nF102-6011").size,
    )
    @Test fun diagnosticIncludesFamilyShelfAndTarget() {
        val report = extractor.extractDetailed(OcrResult("F102-3103", emptyList(), 1))
        assertTrue(report.diagnostics.any {
            it.accepted && it.formatFamily == PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET &&
                it.shelfHint == "F102" && it.targetCode == "3103" &&
                it.matchedSubstring == "F102-3103" && it.confidence == ExtractionConfidence.HIGH
        })
    }

    private fun assertShelfTarget(input: String, shelf: String, target: String) {
        val candidate = extract(input).single()
        assertEquals(target, candidate.targetCode)
        assertEquals(shelf, candidate.shelfHint)
        assertEquals("$shelf-$target", candidate.fullCode)
        assertEquals(PickupCodeFormatFamily.ALPHANUMERIC_SHELF_PLUS_TARGET, candidate.formatFamily)
        assertEquals(ExtractionConfidence.HIGH, candidate.confidence)
    }

    @Test fun onePartPrefix() = assertEquals(listOf(PickupCodeCandidate("4-3-6011", "6011")), extract("4-3-6011"))
    @Test fun twoDigitPrefix() = assertEquals(listOf(PickupCodeCandidate("10-6-7252", "7252")), extract("10-6-7252"))
    @Test fun alternateRealFormatIsHigh() = assertEquals(
        PickupCodeCandidate("2-4-4296", "4296", ExtractionConfidence.HIGH),
        extract("2-4-4296").single(),
    )
    @Test fun twoCodesInOneScreenshot() = assertEquals(listOf("6011", "7252"), extract("4-3-6011\n10-6-7252").map { it.targetCode })
    @Test fun enDash() = assertEquals("4-3-6011", extract("4–3–6011").single().fullCode)
    @Test fun emDash() = assertEquals("4-3-6011", extract("4—3—6011").single().fullCode)
    @Test fun fullWidthDash() = assertEquals("4-3-6011", extract("4－3－6011").single().fullCode)
    @Test fun spacesAroundDashes() = assertEquals("10-6-7252", extract("10 - 6 - 7252").single().fullCode)
    @Test fun embeddedWithPickupCue() = assertEquals("6011", extract("凭4-3-6011到店取件").single().targetCode)
    @Test fun duplicateTargetCode() = assertEquals(1, extract("4-3-6011\n10-6-6011").size)
    @Test fun plainFourDigitsRejected() = assertTrue(extract("6011").isEmpty())
    @Test fun phoneRejected() = assertTrue(extract("联系电话：13800138000\n电话 13-12-3456").isEmpty())
    @Test fun dateAndTimeRejected() = assertTrue(extract("2026-09-30\n10:06\n2026/09/30").isEmpty())
    @Test fun shortPrefixDateWithContextRejected() = assertTrue(extract("日期 1-2-2026\n日期 30-09-2026").isEmpty())
    @Test fun adjacentDigitBoundaryRejected() = assertTrue(extract("14-3-60112\n1234-3-6011").isEmpty())
    @Test fun malformedCodeRejected() = assertTrue(extract("4-3-60I1\n4--3-6011\n4-3-601").isEmpty())
    @Test fun noCandidate() = assertTrue(extract("快递已到站，请及时取件").isEmpty())
    @Test fun unrelatedEmbeddedNumberRejected() = assertTrue(extract("订单号 4-3-6011 已付款").isEmpty())
    @Test fun fallbackElementOnlyWhenTextEmpty() {
        val result = OcrResult("", listOf(OcrTextElement("4-3-6011", null)), 1)
        assertEquals("6011", extractor.extract(result).single().targetCode)
    }
    @Test fun lineContextCannotBeBypassedByElement() {
        val result = OcrResult("电话 13-12-3456", listOf(OcrTextElement("13-12-3456", null)), 1)
        assertTrue(extractor.extract(result).isEmpty())
    }

    @Test fun s1StandaloneCode() = assertEquals("1743", extract("9-3-1743").single().targetCode)
    @Test fun s1EmbeddedCodeWithoutRecognizedChineseCue() = assertEquals("1743", extract("陌生9-3-1743文本").single().targetCode)
    @Test fun s1WithPickupCue() = assertEquals("1743", extract("凭9-3-1743到店取件").single().targetCode)
    @Test fun s1SpacedDashes() = assertEquals("1743", extract("9 - 3 - 1743").single().targetCode)
    @Test fun s1EmDash() = assertEquals("1743", extract("9—3—1743").single().targetCode)
    @Test fun minusSign() = assertEquals("1743", extract("9−3−1743").single().targetCode)
    @Test fun separatedElements() = assertEquals(
        PickupCodeCandidate("9-3-1743", "1743"),
        structured("9", "-", "3", "-", "1743").single(),
    )
    @Test fun trailingPrefixElement() = assertEquals(
        "1743", structured("9-3-", "1743").single().targetCode,
    )
    @Test fun surroundedByChineseElements() = assertEquals(
        "1743", structured("凭", "9", "-", "3", "-", "1743", "到").single().targetCode,
    )
    @Test fun twoDigitFirstElement() = assertEquals(
        "7252", structured("10", "-", "6", "-", "7252").single().targetCode,
    )
    @Test fun fullSmsUiNumbersDoNotHideCode() {
        val lines = listOf(
            OcrTextLine("电话 13800138000", null, emptyList()),
            OcrTextLine("2026-09-30 10:06", null, emptyList()),
            OcrTextLine("陌生9-3-1743文本", null, emptyList()),
        )
        val result = OcrResult("电话 13800138000\n2026-09-30 10:06\n陌生9-3-1743文本", emptyList(), 1,
            blocks = listOf(OcrTextBlock("SMS", null, lines)))
        assertEquals(listOf("1743"), extractor.extract(result).map { it.targetCode })
    }
    @Test fun alternativeSeparatorIsPossibleAndNotHigh() = assertEquals(
        ExtractionConfidence.POSSIBLE, extract("9 / 3 / 1743").single().confidence,
    )
    @Test fun ordinaryFourDigitNumbersRemainRejected() = assertTrue(extract("2026\n1743\n0400").isEmpty())
    @Test fun duplicateFromTwoLinesRemainsOneCandidate() = assertEquals(1, extract("9-3-1743\n10-6-1743").size)
    @Test fun largeGeometryGapDoesNotReconstructCode() {
        val tokens = listOf("9", "-", "3", "-", "1743")
        val elements = tokens.mapIndexed { index, token ->
            val x = if (index == 4) 500 else index * 25
            PickupCodeOcrElement(token, ElementBounds(x, 0, x + 20, 20))
        }
        assertEquals(listOf("9 - 3 -", "1743"), extractor.reconstructTokens(elements))
    }
    @Test fun nearbyGeometryKeepsSplitCodeTogether() {
        val elements = listOf("9", "-", "3", "-", "1743").mapIndexed { index, token ->
            val x = index * 25
            PickupCodeOcrElement(token, ElementBounds(x, 0, x + 20, 20))
        }
        assertEquals(listOf("9 - 3 - 1743"), extractor.reconstructTokens(elements))
    }
    @Test fun verticallyMisalignedElementsAreNotJoined() {
        val elements = listOf(
            PickupCodeOcrElement("9-3-", ElementBounds(0, 0, 45, 20)),
            PickupCodeOcrElement("1743", ElementBounds(50, 50, 100, 70)),
        )
        assertEquals(listOf("9-3-", "1743"), extractor.reconstructTokens(elements))
    }
    @Test fun fullwidthDigitsNormalize() = assertEquals("4296", extract("２-４-４２９６").single().targetCode)

    @Test fun elementSequenceOfFivePartsIsHigh() {
        val result = structuredResult("2 4 4296", listOf("2", "-", "4", "-", "4296"))
        assertEquals(PickupCodeCandidate("2-4-4296", "4296"), extractor.extract(result).single())
    }

    @Test fun elementPrefixAndFinalGroupIsHigh() {
        val result = structuredResult("2-4 4296", listOf("2-4-", "4296"))
        assertEquals(PickupCodeCandidate("2-4-4296", "4296"), extractor.extract(result).single())
    }

    @Test fun crossLineCodeWithinOneBlockIsHigh() {
        val first = line("凭 2-4-", 0, listOf("凭", "2-4-"))
        val second = line("4296 到店取件", 22, listOf("4296", "到店取件"))
        val result = OcrResult("凭 2-4-\n4296 到店取件", emptyList(), 1,
            listOf(OcrTextBlock("", null, listOf(first, second))))
        assertEquals(PickupCodeCandidate("2-4-4296", "4296"), extractor.extract(result).single())
    }

    @Test fun multipleBlocksAllScanned() {
        val first = OcrTextBlock("", null, listOf(line("4-3-6011", 0)))
        val second = OcrTextBlock("", null, listOf(line("10-6-7252", 50)))
        val result = OcrResult("4-3-6011\n10-6-7252", emptyList(), 1, listOf(first, second))
        assertEquals(listOf("6011", "7252"), extractor.extract(result).map { it.targetCode })
    }

    @Test fun lostSeparatorsWithThreeNearbyElementsArePossible() {
        val result = structuredResult("2 4 4296", listOf("2", "4", "4296"))
        assertEquals(PickupCodeCandidate("2-4-4296", "4296", ExtractionConfidence.POSSIBLE),
            extractor.extract(result).single())
    }

    @Test fun lostSeparatorsWithFarElementsAreRejected() {
        val elements = listOf("2", "4", "4296").mapIndexed { index, token ->
            val x = index * 200
            OcrTextElement(token, null, OcrBounds(x, 0, x + 20, 20))
        }
        val line = OcrTextLine("2 4 4296", null, elements, OcrBounds(0, 0, 430, 20))
        val result = OcrResult("2 4 4296", emptyList(), 1, listOf(OcrTextBlock("", null, listOf(line))))
        assertTrue(extractor.extract(result).isEmpty())
        assertTrue(extractor.extractDetailed(result).diagnostics.any {
            it.strategy == ExtractionStrategy.SEPARATOR_LOSS && !it.accepted && it.reason.contains("geometry")
        })
    }

    @Test fun differentBlocksAreNeverStitched() {
        val result = OcrResult("2-4-\n4296", emptyList(), 1, listOf(
            OcrTextBlock("", null, listOf(line("2-4-", 0))),
            OcrTextBlock("", null, listOf(line("4296", 22))),
        ))
        assertTrue(extractor.extract(result).isEmpty())
    }

    @Test fun duplicateStrategiesProduceOneCandidate() {
        val result = structuredResult("2-4-4296", listOf("2", "-", "4", "-", "4296"))
        assertEquals(1, extractor.extract(result).size)
    }

    @Test fun highEvidenceUpgradesEarlierPossible() {
        val result = OcrResult("2 / 4 / 4296\n2-4-4296", emptyList(), 1, listOf(
            OcrTextBlock("", null, listOf(line("2 / 4 / 4296", 0), line("2-4-4296", 30))),
        ))
        assertEquals(ExtractionConfidence.HIGH, extractor.extract(result).single().confidence)
    }

    @Test fun phoneDateAndPlainDigitsRemainRejectedInFullSms() {
        val result = OcrResult("", emptyList(), 1, listOf(OcrTextBlock("", null, listOf(
            line("电话 13-12-3456", 0),
            line("日期 1-2-2026", 30),
            line("13800138000", 60),
            line("4296", 90),
        ))))
        assertTrue(extractor.extract(result).isEmpty())
    }

    @Test fun phoneContextCannotBeBypassedByElementReconstruction() {
        val result = structuredResult("电话 13-12-3456", listOf("13", "-", "12", "-", "3456"))
        assertTrue(extractor.extract(result).isEmpty())
    }

    @Test fun noisyOcrSuffixIsHighAndDiagnosedAsExactSubstring() {
        val text = "2-4-4296H5FK#I 3E"
        val report = extractor.extractDetailed(OcrResult(text, emptyList(), 1))
        assertEquals(PickupCodeCandidate("2-4-4296", "4296"), report.candidates.single())
        assertTrue(report.diagnostics.any {
            it.strategy == ExtractionStrategy.EXACT_LINE && it.accepted &&
                it.matchedSubstring == "2-4-4296" && it.targetCode == "4296" &&
                it.confidence == ExtractionConfidence.HIGH
        })
    }

    @Test fun lettersOnBothSidesAreAllowed() = assertEquals("4296", extract("ABC2-4-4296XYZ").single().targetCode)
    @Test fun chineseAfterCodeIsAllowed() = assertEquals("4296", extract("凭2-4-4296到店取件").single().targetCode)
    @Test fun punctuationAfterCodeIsAllowed() = assertEquals("4296", extract("2-4-4296#").single().targetCode)
    @Test fun letterAndDigitNoiseAfterCodeIsAllowed() = assertEquals("4296", extract("2-4-4296H5FK").single().targetCode)
    @Test fun twoDigitFirstGroupWithLetterSuffixIsAllowed() = assertEquals("4296", extract("12-4-4296ABC").single().targetCode)
    @Test fun orderPrefixDoesNotSuppressClearThreePartCode() = assertEquals("7252", extract("订单A10-6-7252测试").single().targetCode)
    @Test fun fifthDigitAfterTargetIsRejected() = assertTrue(extract("2-4-42967").isEmpty())
    @Test fun longerNumberAfterTargetIsRejected() = assertTrue(extract("2-4-42961234").isEmpty())
    @Test fun threeDigitFirstGroupCannotBeTruncated() = assertTrue(extract("123-4-4296").isEmpty())
    @Test fun codeCannotBeSlicedOutOfContinuousPhoneDigits() = assertTrue(extract("138001380002-4-4296").isEmpty())
    @Test fun twoCodesWithNoisyLetterSuffixesInOneLineAreBothFound() = assertEquals(
        listOf("6011", "7252"),
        extract("4-3-6011xxx 10-6-7252yyy").map { it.targetCode },
    )

    @Test fun noisySuffixUsesSameDetectorInBlockAndElementStrategies() {
        val result = structuredResult("2-4-4296H5FK#I 3E", listOf("2", "-", "4", "-", "4296H5FK#I"))
        val report = extractor.extractDetailed(result)
        assertEquals(listOf("4296"), report.candidates.map { it.targetCode })
        assertTrue(report.diagnostics.any { it.strategy == ExtractionStrategy.BLOCK_TEXT && it.accepted })
        assertTrue(report.diagnostics.any { it.strategy == ExtractionStrategy.ELEMENT_SEQUENCE && it.accepted })
    }

    private fun structuredResult(lineText: String, tokens: List<String>): OcrResult {
        val item = line(lineText, 0, tokens)
        return OcrResult(lineText, emptyList(), 1, listOf(OcrTextBlock("", null, listOf(item))))
    }

    private fun line(text: String, top: Int, tokens: List<String> = emptyList()): OcrTextLine {
        var x = 0
        val elements = tokens.map { token ->
            val width = token.length.coerceAtLeast(1) * 12
            val element = OcrTextElement(token, null, OcrBounds(x, top, x + width, top + 20))
            x += width + 4
            element
        }
        return OcrTextLine(text, null, elements, OcrBounds(0, top, maxOf(x, 80), top + 20))
    }

    private fun structured(vararg tokens: String): List<PickupCodeCandidate> {
        val elements = tokens.map { token -> OcrTextElement(token, null) }
        val line = OcrTextLine("", null, elements)
        return extractor.extract(OcrResult("", emptyList(), 1, listOf(OcrTextBlock("", null, listOf(line)))))
    }
}
