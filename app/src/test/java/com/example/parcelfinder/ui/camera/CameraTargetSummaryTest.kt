package com.example.parcelfinder.ui.camera

import com.example.parcelfinder.domain.feedback.FoundFeedbackState
import com.example.parcelfinder.domain.pickup.SearchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraTargetSummaryTest {
    private fun targets(count: Int) = (1..count).map {
        val code = (1000 + it).toString()
        SearchTarget(code, code)
    }

    @Test fun oneToSixTargetsRemainDirectlyVisible() {
        for (count in 1..6) {
            val layout = targetSummaryLayout(targets(count), emptyMap())
            assertEquals(count, layout.previewTargets.size)
            assertFalse(layout.canExpand)
            assertEquals(Int.MAX_VALUE, layout.previewMaxLines)
        }
    }

    @Test fun sevenToTenTargetsUseTwoLinePreviewAndCanExpand() {
        for (count in 7..10) {
            val layout = targetSummaryLayout(targets(count), emptyMap())
            assertEquals(count, layout.previewTargets.size)
            assertEquals(2, layout.previewMaxLines)
            assertTrue(layout.canExpand)
        }
    }

    @Test fun elevenToTwentyTargetsDefaultToCompactPreview() {
        for (count in 11..20) {
            val layout = targetSummaryLayout(targets(count), emptyMap())
            assertEquals(6, layout.previewTargets.size)
            assertEquals(count, layout.allTargets.size)
            assertTrue(layout.canExpand)
        }
    }

    @Test fun searchingTargetsAppearFirstWithoutChangingInput() {
        val targets = targets(4)
        val original = targets.map(SearchTarget::id)
        val layout = targetSummaryLayout(targets, mapOf(
            targets[0].id to FoundFeedbackState.FOUND,
            targets[2].id to FoundFeedbackState.FOUND,
        ))
        assertEquals(listOf(targets[1], targets[3], targets[0], targets[2]), layout.allTargets)
        assertEquals(original, targets.map(SearchTarget::id))
    }
}
