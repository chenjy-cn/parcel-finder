package com.example.parcelfinder.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetBoxTrackerTest {
    @Test fun boxHoldExpiresIndependently() {
        val tracker = TargetBoxTracker(400L)
        val first = PreviewBoundingBox(10f, 10f, 30f, 30f)
        val second = PreviewBoundingBox(100f, 100f, 130f, 130f)
        tracker.update("2432", first, 1_000L, 10L)
        tracker.update("5821", second, 1_200L, 20L)
        tracker.expire(1_400L)
        assertEquals(listOf("5821"), tracker.visibleBoxes().map { it.targetId })
        tracker.expire(1_600L)
        assertTrue(tracker.visibleBoxes().isEmpty())
    }

    @Test fun smoothingStateDoesNotCrossTargets() {
        val tracker = TargetBoxTracker()
        val a = PreviewBoundingBox(10f, 10f, 30f, 30f)
        val b = PreviewBoundingBox(100f, 100f, 130f, 130f)
        tracker.update("2432", a, 1_000L, 10L)
        tracker.update("5821", b, 1_010L, 20L)
        assertEquals(a, tracker.visibleBoxes().first { it.targetId == "2432" }.box)
        assertEquals(b, tracker.visibleBoxes().first { it.targetId == "5821" }.box)
        tracker.update("2432", PreviewBoundingBox(11f, 10f, 31f, 30f), 1_100L, 30L)
        assertEquals(b, tracker.visibleBoxes().first { it.targetId == "5821" }.box)
        assertFalse(tracker.visibleBoxes().first { it.targetId == "2432" }.box == b)
    }

    @Test fun rebindResetRemovesOldCoordinateBoxes() {
        val tracker = TargetBoxTracker()
        tracker.update("2432", PreviewBoundingBox(1f, 1f, 20f, 20f), 100L, 5L)
        tracker.reset()
        assertTrue(tracker.visibleBoxes().isEmpty())
    }
}
