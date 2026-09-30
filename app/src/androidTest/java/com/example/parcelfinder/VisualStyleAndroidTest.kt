package com.example.parcelfinder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.parcelfinder.domain.feedback.FoundFeedbackState
import com.example.parcelfinder.domain.pickup.ExtractionConfidence
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.ui.camera.CameraDebugDock
import com.example.parcelfinder.ui.camera.CameraPanelState
import com.example.parcelfinder.ui.camera.CameraTopOverlay
import com.example.parcelfinder.ui.photo.CandidateReviewRow
import com.example.parcelfinder.ui.theme.ParcelFinderTheme
import com.example.parcelfinder.ui.theme.TargetLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** Synthetic data only. Compiled, not run on the user's phone during this phase. */
class VisualStyleAndroidTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun longLabelWrapsAtLargeFontWithoutTruncatingLeadingZeroCode() {
        composeRule.setContent {
            ParcelFinderTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                    Box(Modifier.width(180.dp)) { TargetLabel("8-5-0253", "A1-7") }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("A1-7 · 8-5-0253").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        composeRule.runOnIdle {
            assertEquals(1, layouts.size)
            assertFalse(layouts.single().hasVisualOverflow)
        }
    }

    @Test fun allFoundUsesCompletedPrimaryHeading() {
        val target = SearchTarget("0253", "0253", "A1-7")
        composeRule.setContent {
            ParcelFinderTheme {
                CameraTopOverlay(listOf(target), mapOf(target.id to FoundFeedbackState.FOUND), onBack = {})
            }
        }
        composeRule.onNodeWithTag("target_match_status").assertTextEquals("已全部找到（1/1）")
        composeRule.onNodeWithText("正在寻找 1 个取件码").assertDoesNotExist()
        composeRule.onNodeWithText("A1-7 · 0253", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun targetSheetClosesDebugWithoutEndingSearch() {
        val panels = CameraPanelState()
        val targets = (1..10).map { SearchTarget("$it", "$it") }
        var backCalls = 0
        composeRule.setContent {
            ParcelFinderTheme {
                Box(Modifier.fillMaxSize()) {
                    CameraTopOverlay(targets, emptyMap(), onBack = { backCalls++ }, panels = panels)
                    CameraDebugDock(true, true, modifier = Modifier.align(Alignment.BottomCenter), panels = panels) { }
                }
            }
        }
        composeRule.runOnIdle { panels.toggleDebug() }
        composeRule.onNodeWithTag("camera_debug_panel").assertExists()
        composeRule.onNodeWithTag("camera_target_expand").performClick()
        composeRule.onNodeWithTag("camera_target_panel").assertExists()
        composeRule.onNodeWithTag("camera_debug_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_target_close").performClick()
        composeRule.onNodeWithTag("camera_debug_panel").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, backCalls) }
    }

    @Test fun possibleCandidateIsNotSelectedByRendering() {
        var selectionCalls = 0
        composeRule.setContent {
            ParcelFinderTheme {
                CandidateReviewRow(
                    candidate = PickupCodeCandidate("A1-7-0253", "0253", ExtractionConfidence.POSSIBLE, "A1-7"),
                    selected = false, enabled = true, shelfConflict = false, debugSource = null,
                    onCheckedChange = { selectionCalls++ },
                )
            }
        }
        composeRule.onNodeWithText("可能的取件码，请确认").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("选择取件码 0253，货架 A1-7").assertIsOff()
        composeRule.runOnIdle { assertEquals(0, selectionCalls) }
    }
}
