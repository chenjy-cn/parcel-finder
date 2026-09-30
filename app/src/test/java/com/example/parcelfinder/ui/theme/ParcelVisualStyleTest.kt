package com.example.parcelfinder.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ParcelVisualStyleTest {
    private fun contrast(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + 0.05f) / (min(a.luminance(), b.luminance()) + 0.05f)

    @Test fun smallOverlayTextMeetsContrastAfterCompositingOverBrightDarkAndColoredFrames() {
        val frames = listOf(Color.White, Color.Black, Color.Gray, Color.Red, Color.Green, Color.Blue)
        val foregrounds = listOf(ParcelStyle.OnOverlay, ParcelStyle.OverlaySecondary,
            ParcelStyle.FoundOnDark, ParcelStyle.WarningOnDark)
        for (frame in frames) for (surface in listOf(ParcelStyle.TopSurface, ParcelStyle.PanelSurface,
            ParcelStyle.SearchingSurface, ParcelStyle.FoundSurface)) {
            val composite = surface.compositeOver(frame)
            for (text in foregrounds) assertTrue("Text contrast must be >= 4.5:1",
                contrast(text, composite) >= 4.5f)
        }
    }

    @Test fun foundTextIsOpaqueAndNeverUsesDisabledAlpha() {
        listOf(ParcelStyle.OnOverlay, ParcelStyle.OverlaySecondary, ParcelStyle.FoundOnDark).forEach {
            assertEquals(1f, it.alpha, 0f)
        }
        assertEquals(14.sp, ParcelStyle.TargetCode.fontSize)
    }

    @Test fun readingPageSecondaryTextAndBrandButtonMeetContrast() {
        for (surface in listOf(ParcelStyle.Page, Color.White)) {
            for (text in listOf(ParcelStyle.Ink, ParcelStyle.SecondaryInk, ParcelStyle.WarningOnLight)) {
                assertTrue(contrast(text, surface) >= 4.5f)
            }
        }
        assertTrue(contrast(Color.White, ParcelStyle.Brand) >= 4.5f)
    }

    @Test fun shelfAndCodeKeepExactTextAndLeadingZerosWithIndependentTypeStyles() {
        val text = targetLabelText("0253", "A1-7", ParcelStyle.OnOverlay, ParcelStyle.OverlaySecondary)
        assertEquals("A1-7 · 0253", text.text)
        val code = text.spanStyles.last()
        assertEquals("0253", text.text.substring(code.start, code.end))
        assertEquals(14.sp, code.item.fontSize)
        assertEquals(ParcelStyle.TargetCode.fontWeight, code.item.fontWeight)
        assertEquals(13.sp, text.spanStyles.first().item.fontSize)
    }

    @Test fun codeWithoutShelfIsNotReformatted() {
        assertEquals("8-5-0253", targetLabelText("8-5-0253", null,
            ParcelStyle.OnOverlay, ParcelStyle.OverlaySecondary).text)
    }
}
