package com.example.parcelfinder.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraAnalysisResolutionPolicyTest {
    @Test
    fun highestPixelAreaIsFirstAndDuplicatesAreRemoved() {
        val sizes = listOf(
            AnalysisDimensions(640, 480),
            AnalysisDimensions(3840, 2160),
            AnalysisDimensions(4096, 3072),
            AnalysisDimensions(4096, 3072),
            AnalysisDimensions(1920, 1080),
        )

        assertEquals(
            listOf(
                AnalysisDimensions(4096, 3072),
                AnalysisDimensions(3840, 2160),
                AnalysisDimensions(1920, 1080),
                AnalysisDimensions(640, 480),
            ),
            CameraAnalysisResolutionPolicy.orderedDimensions(sizes),
        )
        assertEquals(
            AnalysisDimensions(4096, 3072),
            CameraAnalysisResolutionPolicy.requestedDimensions(sizes),
        )
        assertEquals(
            AnalysisDimensions(3840, 2160),
            CameraAnalysisResolutionPolicy.requestedDimensions(sizes, rank = 1),
        )
    }

    @Test
    fun invalidSizesCannotBecomeCandidates() {
        val sizes = listOf(AnalysisDimensions(0, 480), AnalysisDimensions(640, -1))

        assertEquals(emptyList<AnalysisDimensions>(), CameraAnalysisResolutionPolicy.orderedDimensions(sizes))
        assertNull(CameraAnalysisResolutionPolicy.requestedDimensions(sizes))
    }
}
