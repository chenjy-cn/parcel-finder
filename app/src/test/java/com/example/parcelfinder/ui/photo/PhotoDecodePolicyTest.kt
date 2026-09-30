package com.example.parcelfinder.ui.photo

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoDecodePolicyTest {
    @Test fun commonTwelveMegapixelImageKeepsOriginalResolution() {
        assertEquals(1, PhotoDecodePolicy.sampleSize(4032, 3024))
    }

    @Test fun fortyEightMegapixelImageIsDownsampledToAboutTwelveMegapixels() {
        assertEquals(2, PhotoDecodePolicy.sampleSize(8000, 6000))
    }

    @Test fun veryLargeImageIsBoundedByPixelAndDimensionLimits() {
        assertEquals(4, PhotoDecodePolicy.sampleSize(12000, 9000))
    }
}
