package com.example.parcelfinder.ui.photo

import org.junit.Assert.assertEquals
import org.junit.Test

class FitImageCoordinateMapperTest {
    @Test fun exactImageToViewMapping() {
        val mapper = FitImageCoordinateMapper(100, 100, 100, 100)
        assertEquals(PhotoRect(10f, 20f, 50f, 60f), mapper.map(PhotoRect(10f, 20f, 50f, 60f)))
    }

    @Test fun portraitImageFitsTallViewWithoutOffset() {
        val mapper = FitImageCoordinateMapper(500, 1000, 250, 500)
        assertEquals(PhotoRect(25f, 50f, 125f, 250f), mapper.map(PhotoRect(50f, 100f, 250f, 500f)))
    }

    @Test fun landscapeImageFitsWideViewWithoutOffset() {
        val mapper = FitImageCoordinateMapper(1000, 500, 500, 250)
        assertEquals(PhotoRect(50f, 25f, 250f, 125f), mapper.map(PhotoRect(100f, 50f, 500f, 250f)))
    }

    @Test fun fitAddsTopBottomLetterboxForLandscapePhotoInPortraitView() {
        val mapper = FitImageCoordinateMapper(1000, 500, 500, 1000)
        assertEquals(375f, mapper.offsetY)
        assertEquals(PhotoRect(50f, 400f, 250f, 500f), mapper.map(PhotoRect(100f, 50f, 500f, 250f)))
    }

    @Test fun fitAddsLeftRightLetterboxForPortraitPhotoInLandscapeView() {
        val mapper = FitImageCoordinateMapper(500, 1000, 1000, 500)
        assertEquals(375f, mapper.offsetX)
        assertEquals(PhotoRect(400f, 50f, 500f, 250f), mapper.map(PhotoRect(50f, 100f, 250f, 500f)))
    }
}
