package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundingBoxStabilizerTest {
    private val stabilizer = BoundingBoxStabilizer()

    @Test
    fun firstBoxIsShownWithoutDelay() {
        val box = box(0f)

        assertEquals(box, stabilizer.update(box, 0L, "2432"))
    }

    @Test
    fun smallJitterMovesLessThanRawBox() {
        stabilizer.update(box(0f), 0L, "2432")
        val first = stabilizer.update(box(5f), 150L, "2432")!!
        val second = stabilizer.update(box(-5f), 300L, "2432")!!

        assertTrue(first.left in 0f..5f)
        assertTrue(first.left < 5f)
        assertTrue(kotlin.math.abs(second.left - first.left) < 10f)
    }

    @Test
    fun slowMovementContinuesToFollow() {
        stabilizer.update(box(0f), 0L, "2432")
        var shown = box(0f)
        for (step in 1..10) {
            shown = stabilizer.update(box(step * 10f), step * 150L, "2432")!!
        }

        assertTrue(shown.left > 85f)
        assertTrue(shown.left <= 100f)
    }

    @Test
    fun largeJumpSnapsImmediately() {
        stabilizer.update(box(0f), 0L, "2432")
        val moved = box(300f)

        assertEquals(moved, stabilizer.update(moved, 150L, "2432"))
    }

    @Test
    fun noMatchDoesNotCreateBoxOrConsumeHold() {
        stabilizer.update(box(0f), 0L, "2432")

        assertNull(stabilizer.update(null, 150L, "2432"))
        val recaptured = stabilizer.update(box(5f), 300L, "2432")!!
        assertTrue(recaptured.left < 5f)
    }

    @Test
    fun reacquisitionAfterHoldExpiryStartsFromRawBox() {
        stabilizer.update(box(0f), 0L, "2432")
        val recaptured = box(5f)

        assertEquals(recaptured, stabilizer.update(recaptured, 400L, "2432"))
    }

    @Test
    fun targetChangeDiscardsPreviousPosition() {
        stabilizer.update(box(0f), 0L, "2432")
        val newTarget = box(5f)

        assertEquals(newTarget, stabilizer.update(newTarget, 150L, "5678"))
    }

    @Test
    fun cameraOrSessionResetDiscardsPreviousPosition() {
        stabilizer.update(box(0f), 0L, "2432")
        stabilizer.reset()
        val newSessionBox = box(5f)

        assertEquals(newSessionBox, stabilizer.update(newSessionBox, 150L, "2432"))
    }

    @Test
    fun resolutionRebindResetDoesNotSmoothAgainstOldCoordinateSpace() {
        stabilizer.update(box(0f), 0L, "2432")
        // CameraController 的 onResolutionChanging 回调执行同一 reset。
        stabilizer.reset()
        val firstBoxAtNewResolution = box(5f)

        assertEquals(firstBoxAtNewResolution, stabilizer.update(firstBoxAtNewResolution, 150L, "2432"))
    }

    @Test
    fun invalidInputNeverCreatesInvalidOutput() {
        stabilizer.update(box(0f), 0L, "2432")
        assertNull(stabilizer.update(PreviewBoundingBox(Float.NaN, 0f, 100f, 50f), 150L, "2432"))
        assertNull(stabilizer.update(PreviewBoundingBox(100f, 0f, 0f, 50f), 300L, "2432"))

        val valid = stabilizer.update(box(5f), 450L, "2432")!!
        assertTrue(valid.width > 0f && valid.height > 0f)
        assertTrue(valid.left.isFinite() && valid.right.isFinite())
        assertEquals(box(5f), valid)
    }

    private fun box(left: Float) = PreviewBoundingBox(left, 0f, left + 100f, 50f)
}
