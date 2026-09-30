package com.example.parcelfinder

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.ui.camera.CameraTopOverlay
import com.example.parcelfinder.ui.camera.CameraScreen
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test

/** Compiled during UI polish; connected tests are deferred to protect the installed app. */
class CameraTargetSummaryAndroidTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun twentyTargetsExpandAndCollapseWithoutPermanentPanel() {
        var backCalls = 0
        val targets = (1..20).map {
            val code = (1000 + it).toString()
            SearchTarget(code, code)
        }
        composeRule.setContent {
            MaterialTheme { CameraTopOverlay(targets, emptyMap(), onBack = { backCalls++ }) }
        }
        composeRule.onNodeWithTag("target_match_status").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_target_expand").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_target_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_target_expand").performClick()
        composeRule.onNodeWithTag("camera_target_panel").assertExists()
        composeRule.onNodeWithTag("camera_target_list").performScrollToIndex(19)
        composeRule.onNodeWithTag("target_list_${targets.last().id}").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_target_close").performClick()
        composeRule.onNodeWithTag("camera_target_panel").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, backCalls) }
        composeRule.onNodeWithTag("camera_back").performClick()
        composeRule.runOnIdle { assertEquals(1, backCalls) }
    }

    @Test fun sixTargetsNeedNoExpandControl() {
        val targets = (1..6).map {
            val code = (1000 + it).toString()
            SearchTarget(code, code)
        }
        composeRule.setContent {
            MaterialTheme { CameraTopOverlay(targets, emptyMap(), onBack = {}) }
        }
        composeRule.onNodeWithTag("camera_target_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_target_expand").assertDoesNotExist()
    }

    @Test fun emptyTargetSessionShowsExplanationWithoutStartingCamera() {
        composeRule.setContent {
            MaterialTheme {
                CameraScreen(
                    targets = emptyList(),
                    targetStates = emptyMap(),
                    ocrEngineFactory = { error("Camera must not start without targets") },
                    permissionRequestAlreadyMade = false,
                    onPermissionRequestStarted = { error("Permission must not be requested") },
                    onFrameMatches = { _, _ -> false },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithTag("camera_empty_targets").assertIsDisplayed()
    }
}
