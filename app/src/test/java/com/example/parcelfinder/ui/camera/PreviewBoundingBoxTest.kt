package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviewBoundingBoxTest {
    @Test
    fun `keeps a center box inside preview`() {
        val result = PreviewBoundingBox(100f, 200f, 300f, 400f).clippedTo(1080, 1920)

        assertEquals(PreviewBoundingBox(100f, 200f, 300f, 400f), result)
    }

    @Test
    fun `sorts inverted coordinates without negative size`() {
        val result = PreviewBoundingBox(300f, 400f, 100f, 200f).clippedTo(1080, 1920)

        assertEquals(PreviewBoundingBox(100f, 200f, 300f, 400f), result)
    }

    @Test
    fun `clips upper left edge`() {
        val result = PreviewBoundingBox(-40f, -20f, 120f, 80f).clippedTo(1080, 1920)

        assertEquals(PreviewBoundingBox(0f, 0f, 120f, 80f), result)
    }

    @Test
    fun `clips lower right edge`() {
        val result = PreviewBoundingBox(900f, 1700f, 1200f, 2100f).clippedTo(1080, 1920)

        assertEquals(PreviewBoundingBox(900f, 1700f, 1080f, 1920f), result)
    }

    @Test
    fun `drops a box completely outside preview`() {
        val result = PreviewBoundingBox(-300f, 100f, -10f, 200f).clippedTo(1080, 1920)

        assertNull(result)
    }

    @Test
    fun `drops a zero width box`() {
        val result = PreviewBoundingBox(100f, 200f, 100f, 300f).clippedTo(1080, 1920)

        assertNull(result)
    }

    @Test
    fun `drops non finite coordinates`() {
        val result = PreviewBoundingBox(Float.NaN, 0f, 100f, 100f).clippedTo(1080, 1920)

        assertNull(result)
    }
}
