package com.example.parcelfinder.ui.camera

import android.graphics.Matrix
import android.graphics.Rect
import android.util.Size
import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.OutputTransform
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@TransformExperimental
class BoundingBoxCoordinateMapperTest {
    private val mapper = BoundingBoxCoordinateMapper()

    @Test
    fun rotation0MapsCenterBox() {
        val result = mapper.mapRectToPreview(
            sourceBoundingBox = Rect(100, 100, 200, 200),
            sourceTransform = outputTransform(Matrix()),
            previewTransform = outputTransform(
                matrixOf(
                    2f, 0f, 0f,
                    0f, 2f, 0f,
                    0f, 0f, 1f,
                ),
            ),
            previewWidth = 1280,
            previewHeight = 960,
        )

        assertBoxEquals(PreviewBoundingBox(200f, 200f, 400f, 400f), result.boundingBox)
    }

    @Test
    fun rotation90MapsRotatedMlKitCoordinates() {
        val sourceRotation = matrixOf(
            0f, -1f, 480f,
            1f, 0f, 0f,
            0f, 0f, 1f,
        )
        val result = mapper.mapRectToPreview(
            sourceBoundingBox = Rect(100, 200, 200, 300),
            sourceTransform = outputTransform(sourceRotation),
            previewTransform = outputTransform(Matrix()),
            previewWidth = 640,
            previewHeight = 480,
        )

        assertBoxEquals(PreviewBoundingBox(200f, 280f, 300f, 380f), result.boundingBox)
    }

    @Test
    fun fillCenterMapsCenterAcrossDifferentAspectRatio() {
        val result = mapWithPortraitCenterCrop(Rect(280, 200, 360, 280))

        assertBoxEquals(PreviewBoundingBox(380f, 800f, 700f, 1120f), result.boundingBox)
    }

    @Test
    fun fillCenterClipsUpperLeftBoxToPreview() {
        val result = mapWithPortraitCenterCrop(Rect(0, 0, 200, 100))

        assertBoxEquals(PreviewBoundingBox(0f, 0f, 60f, 400f), result.boundingBox)
    }

    @Test
    fun fillCenterClipsLowerRightBoxToPreview() {
        val result = mapWithPortraitCenterCrop(Rect(440, 380, 640, 480))

        val box = result.boundingBox
        assertNotNull(box)
        assertBoxEquals(PreviewBoundingBox(1020f, 1520f, 1080f, 1920f), box)
        assertTrue(box!!.width > 0f)
        assertTrue(box.height > 0f)
    }

    @Test
    fun dropsBoxFullyOutsideCenterCrop() {
        val result = mapWithPortraitCenterCrop(Rect(0, 100, 100, 200))

        assertNull(result.boundingBox)
    }

    private fun mapWithPortraitCenterCrop(sourceBox: Rect): BoundingBoxMappingResult =
        mapper.mapRectToPreview(
            sourceBoundingBox = sourceBox,
            sourceTransform = outputTransform(Matrix()),
            // 640x480 → 1080x1920 的 FILL_CENTER：scale=4，水平方向居中裁掉 740 px。
            previewTransform = outputTransform(
                matrixOf(
                    4f, 0f, -740f,
                    0f, 4f, 0f,
                    0f, 0f, 1f,
                ),
            ),
            previewWidth = 1080,
            previewHeight = 1920,
        )

    private fun outputTransform(matrix: Matrix): OutputTransform = OutputTransform(
        matrix,
        Size(640, 480),
    )

    private fun matrixOf(vararg values: Float): Matrix = Matrix().apply {
        setValues(values)
    }

    private fun assertBoxEquals(expected: PreviewBoundingBox, actual: PreviewBoundingBox?) {
        assertNotNull(actual)
        assertEquals(expected.left, actual!!.left, TOLERANCE)
        assertEquals(expected.top, actual.top, TOLERANCE)
        assertEquals(expected.right, actual.right, TOLERANCE)
        assertEquals(expected.bottom, actual.bottom, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.01f
    }
}
