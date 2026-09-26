package com.example.parcelfinder.domain.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoundFeedbackControllerTest {
    @Test
    fun firstMatchTriggersFeedback() {
        assertTrue(FoundFeedbackController().onMatch(1L, "2432", 1_000L))
    }

    @Test
    fun continuousMatchesDoNotRepeatFeedback() {
        val controller = FoundFeedbackController()
        assertTrue(controller.onMatch(1L, "2432", 1_000L))
        assertFalse(controller.onMatch(1L, "2432", 1_150L))
        assertFalse(controller.onMatch(1L, "2432", 1_300L))
    }

    @Test
    fun briefNoMatchWithinHoldDoesNotRearm() {
        val controller = FoundFeedbackController()
        controller.onMatch(1L, "2432", 1_000L)
        controller.onNoMatch(1L, "2432", 1_600L)
        assertEquals(FoundFeedbackState.FOUND, controller.snapshot().state)
        assertFalse(controller.onMatch(1L, "2432", 1_650L))
    }

    @Test
    fun expiredHoldRearmsAndNextMatchTriggersFeedback() {
        val controller = FoundFeedbackController()
        controller.onMatch(1L, "2432", 1_000L)
        controller.onNoMatch(1L, "2432", 1_800L)
        assertEquals(FoundFeedbackState.SEARCHING, controller.snapshot().state)
        assertTrue(controller.onMatch(1L, "2432", 1_900L))
    }

    @Test
    fun targetChangeRearms() {
        val controller = FoundFeedbackController()
        controller.onMatch(1L, "2432", 1_000L)
        assertTrue(controller.onMatch(1L, "5678", 1_100L))
        assertEquals("5678", controller.snapshot().target)
    }

    @Test
    fun newSessionWithSameTargetRearms() {
        val controller = FoundFeedbackController()
        controller.onMatch(1L, "2432", 1_000L)
        controller.resetForSession(2L, "2432")
        assertEquals(FoundFeedbackState.SEARCHING, controller.snapshot().state)
        assertTrue(controller.onMatch(2L, "2432", 1_100L))
    }

    @Test
    fun explicitResetClearsPreviousFoundState() {
        val controller = FoundFeedbackController()
        controller.onMatch(1L, "2432", 1_000L)
        controller.reset()
        assertEquals(FoundFeedbackSnapshot(), controller.snapshot())
        assertTrue(controller.onMatch(2L, "2432", 1_100L))
    }

    @Test
    fun restoredFoundSessionDoesNotVibrateAgain() {
        val beforeRecreation = FoundFeedbackController()
        beforeRecreation.onMatch(1L, "2432", 1_000L)
        val afterRecreation = FoundFeedbackController(initialSnapshot = beforeRecreation.snapshot())
        assertFalse(afterRecreation.onMatch(1L, "2432", 1_200L))
        assertFalse(afterRecreation.onMatch(1L, "2432", 3_000L))
    }

    @Test
    fun noMatchWithoutPriorFoundCannotTriggerFeedback() {
        val controller = FoundFeedbackController()
        controller.onNoMatch(1L, "2432", 1_000L)
        assertEquals(FoundFeedbackState.SEARCHING, controller.snapshot().state)
    }
}
