package com.example.parcelfinder.domain.feedback

import com.example.parcelfinder.domain.pickup.SearchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTargetFoundFeedbackTest {
    private val targets = listOf("2432", "5821", "7356").map { SearchTarget(it, it) }

    @Test fun eachTargetHasIndependentFoundHoldAndRearm() {
        val feedback = MultiTargetFoundFeedback()
        feedback.resetForSession(1L, targets)
        assertTrue(feedback.update(1L, targets, setOf("2432"), 1_000L))
        assertFalse(feedback.update(1L, targets, emptySet(), 1_500L))
        assertEquals(FoundFeedbackState.FOUND, feedback.states()["2432"])
        assertTrue(feedback.update(1L, targets, setOf("5821"), 1_600L))
        assertEquals(FoundFeedbackState.FOUND, feedback.states()["5821"])
        assertEquals(FoundFeedbackState.FOUND, feedback.states()["2432"])
        assertFalse(feedback.update(1L, targets, emptySet(), 1_801L))
        assertEquals(FoundFeedbackState.SEARCHING, feedback.states()["2432"])
        assertEquals(FoundFeedbackState.FOUND, feedback.states()["5821"])
        assertTrue(feedback.update(1L, targets, setOf("2432"), 1_900L))
    }

    @Test fun simultaneousNewTargetsRequestOnlyOneVibration() {
        val feedback = MultiTargetFoundFeedback()
        feedback.resetForSession(2L, targets)
        assertTrue(feedback.update(2L, targets, targets.mapTo(mutableSetOf()) { it.id }, 100L))
        assertEquals(3, feedback.states().values.count { it == FoundFeedbackState.FOUND })
        assertFalse(feedback.update(2L, targets, targets.mapTo(mutableSetOf()) { it.id }, 200L))
    }

    @Test fun restoredSnapshotsDoNotRepeatFeedback() {
        val first = MultiTargetFoundFeedback()
        first.resetForSession(3L, targets)
        assertTrue(first.update(3L, targets, setOf("2432"), 1_000L))
        val restored = MultiTargetFoundFeedback()
        restored.restore(first.snapshots())
        assertFalse(restored.update(3L, targets, setOf("2432"), 1_100L))
    }
}
