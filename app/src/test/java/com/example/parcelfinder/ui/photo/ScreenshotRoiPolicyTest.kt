package com.example.parcelfinder.ui.photo

import com.example.parcelfinder.domain.pickup.PickupCodeExtractor
import com.example.parcelfinder.ocr.OcrBounds
import com.example.parcelfinder.ocr.OcrResult
import com.example.parcelfinder.ocr.OcrTextBlock
import com.example.parcelfinder.ocr.OcrTextElement
import com.example.parcelfinder.ocr.OcrTextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotRoiPolicyTest {
    private val extractor = PickupCodeExtractor()

    @Test fun noisyElementGetsPriorityOverWholeLine() {
        val elementBounds = OcrBounds(100, 80, 230, 105)
        val line = OcrTextLine("取货码 3A302-40128 到店", null,
            listOf(OcrTextElement("3A302-40128", null, elementBounds)),
            OcrBounds(0, 75, 350, 110))
        val result = OcrResult(line.text, emptyList(), 1,
            listOf(OcrTextBlock(line.text, null, listOf(line))))
        val regions = ScreenshotRoiPolicy.suspiciousRegions(result, extractor)
        assertEquals(1, regions.size)
        assertEquals(elementBounds, regions.single().bounds)
        assertEquals("3A302-40128", regions.single().text)
    }

    @Test fun cleanElementDoesNotWasteRoiAttempt() {
        val line = OcrTextLine("A302-4012", null,
            listOf(OcrTextElement("A302-4012", null, OcrBounds(20, 20, 100, 40))),
            OcrBounds(20, 20, 100, 40))
        val result = OcrResult(line.text, emptyList(), 1,
            listOf(OcrTextBlock(line.text, null, listOf(line))))
        assertTrue(ScreenshotRoiPolicy.suspiciousRegions(result, extractor).isEmpty())
    }

    @Test fun fallbackToLineWhenElementDoesNotContainFullCodeShape() {
        val line = OcrTextLine("F102-3I03", null,
            listOf(OcrTextElement("F102", null, OcrBounds(10, 10, 45, 35)),
                OcrTextElement("-3I03", null, OcrBounds(47, 10, 100, 35))),
            OcrBounds(10, 10, 100, 35))
        val result = OcrResult(line.text, emptyList(), 1,
            listOf(OcrTextBlock(line.text, null, listOf(line))))
        assertEquals(line.geometry, ScreenshotRoiPolicy.suspiciousRegions(result, extractor).single().bounds)
    }

    @Test fun recoveryRoiCountIsBounded() {
        val elements = (0 until 20).map { index ->
            OcrTextElement("3A302-40128", null, OcrBounds(10, index * 30, 100, index * 30 + 20))
        }
        val result = OcrResult("", elements, 1)
        assertEquals(ScreenshotRoiPolicy.MAX_RECOVERY_ROIS,
            ScreenshotRoiPolicy.suspiciousRegions(result, extractor).size)
    }

    @Test fun chineseHighAtSameGeometrySuppressesLatinNoisyRoi() {
        val bounds = OcrBounds(100, 80, 220, 110)
        val latin = resultWithElement("3A302-40128", bounds)
        val chinese = resultWithElement("A302-4012", bounds)
        assertTrue(ScreenshotRoiPolicy.ensembleRegions(listOf(latin, chinese), extractor,
            setOf("4012")).isEmpty())
    }

    @Test fun sameSuspiciousAreaFromBothRecognizersUsesOneRoi() {
        val bounds = OcrBounds(100, 80, 220, 110)
        val latin = resultWithElement("3A302-40128", bounds)
        val chinese = resultWithElement("3A302-40128", bounds)
        assertEquals(1, ScreenshotRoiPolicy.ensembleRegions(listOf(latin, chinese), extractor,
            emptySet()).size)
    }

    @Test fun cropPadsProportionallyAndClampsToImage() {
        val crop = ScreenshotRoiCropPlanner.plan(OcrBounds(2, 3, 102, 43), 200, 100)
        assertNotNull(crop)
        assertEquals(0, crop!!.left)
        assertEquals(0, crop.top)
        assertTrue(crop.width > 100)
        assertTrue(crop.height > 40)
        assertTrue(crop.outputWidth > crop.width)
        assertTrue(crop.outputHeight > crop.height)
    }

    @Test fun largeCropRespectsPixelAndSideLimits() {
        val crop = ScreenshotRoiCropPlanner.plan(OcrBounds(0, 0, 3000, 2000), 4000, 3000)!!
        assertTrue(crop.outputWidth <= 1200)
        assertTrue(crop.outputHeight <= 1200)
        assertTrue(crop.outputWidth.toLong() * crop.outputHeight <= 1_000_000L)
    }

    @Test fun invalidOrOffImageCropIsRejected() {
        assertFalse(ScreenshotRoiCropPlanner.plan(OcrBounds(10, 10, 10, 20), 100, 100) != null)
        assertFalse(ScreenshotRoiCropPlanner.plan(OcrBounds(200, 200, 240, 220), 100, 100) != null)
    }

    private fun resultWithElement(text: String, bounds: OcrBounds): OcrResult = OcrResult(
        text, emptyList(), 1, listOf(OcrTextBlock(text, null, listOf(
            OcrTextLine(text, null, listOf(OcrTextElement(text, null, bounds)), bounds),
        ))),
    )
}
