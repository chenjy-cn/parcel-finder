package com.example.parcelfinder

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

class ParcelFinderFlowTest {
    private val permissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(permissionRule)
        .around(composeRule)

    @Test
    fun cameraCanReceiveFramesAndRecoverAcrossLifecycleChanges() {
        composeRule.onNodeWithTag("pickup_code_input").performTextInput("2432")
        composeRule.onNodeWithTag("camera_search_button").performClick()

        composeRule.onNodeWithTag("target_match_status").assertIsDisplayed()
        val frameBeforeBackground = waitForCameraFrame()
        val ocrBeforeBackground = waitForOcrFrame()

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForCameraFrame(previousFrameText = frameBeforeBackground)
        waitForOcrFrame(previousOcrText = ocrBeforeBackground)

        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("快递找件").assertIsDisplayed()

        composeRule.onNodeWithTag("camera_search_button").performClick()
        composeRule.onNodeWithTag("target_match_status").assertIsDisplayed()
        waitForCameraFrame()
        waitForOcrFrame()
        composeRule.onNodeWithTag("camera_preview").assertIsDisplayed()
    }

    @Test
    fun searchSessionSurvivesActivityRecreation() {
        composeRule.onNodeWithTag("pickup_code_input").performTextInput("2432")
        composeRule.onNodeWithTag("camera_search_button").performClick()
        waitForCameraFrame()
        waitForOcrFrame()

        composeRule.activityRule.scenario.recreate()

        composeRule.onNodeWithTag("target_match_status").assertIsDisplayed()
        waitForCameraFrame()
        waitForOcrFrame()
        composeRule.onNodeWithTag("camera_preview").assertIsDisplayed()
    }

    @Test
    fun multipleTargetsRemainOnCameraAfterRecreationAndBackToEditor() {
        composeRule.onNodeWithTag("pickup_code_input").performTextInput("2432")
        composeRule.onNodeWithTag("add_target").performClick()
        composeRule.onNodeWithTag("pickup_code_input").performTextInput("5821")
        composeRule.onNodeWithTag("add_target").performClick()
        composeRule.onNodeWithTag("camera_search_button").performClick()
        composeRule.onNodeWithTag("debug_details_panel").assertDoesNotExist()
        openDebugDetails()
        composeRule.onNodeWithTag("target_state_2432").assertIsDisplayed()
        composeRule.onNodeWithTag("target_state_5821").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        openDebugDetails()
        composeRule.onNodeWithTag("target_state_2432").assertIsDisplayed()
        composeRule.onNodeWithTag("target_state_5821").assertIsDisplayed()
        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithTag("target_2432").assertIsDisplayed()
        composeRule.onNodeWithTag("target_5821").assertIsDisplayed()
    }

    private fun waitForCameraFrame(previousFrameText: String? = null): String {
        openDebugDetails()
        var currentFrameText = ""
        composeRule.waitUntil(timeoutMillis = 15_000) {
            val nodes = composeRule.onAllNodesWithTag("frame_metadata").fetchSemanticsNodes()
            currentFrameText = nodes.firstOrNull()?.config?.let { configuration ->
                configuration[SemanticsProperties.Text].joinToString(separator = "")
            }.orEmpty()
            currentFrameText.isNotEmpty() && currentFrameText != previousFrameText
        }
        return currentFrameText
    }

    private fun waitForOcrFrame(previousOcrText: String? = null): String {
        openDebugDetails()
        var currentOcrText = ""
        composeRule.waitUntil(timeoutMillis = 20_000) {
            val nodes = composeRule.onAllNodesWithTag("ocr_processed_count").fetchSemanticsNodes()
            currentOcrText = nodes.firstOrNull()?.config?.let { configuration ->
                configuration[SemanticsProperties.Text].joinToString(separator = "")
            }.orEmpty()
            val processedCount = currentOcrText.substringAfterLast(' ').toLongOrNull() ?: 0L
            processedCount > 0L && currentOcrText != previousOcrText
        }
        return currentOcrText
    }

    private fun openDebugDetails() {
        if (composeRule.onAllNodesWithTag("camera_debug_panel").fetchSemanticsNodes().isEmpty()) {
            composeRule.onNodeWithTag("camera_debug_toggle").performClick()
        }
        if (composeRule.onAllNodesWithTag("debug_details_panel").fetchSemanticsNodes().isEmpty()) {
            composeRule.onNodeWithTag("debug_details_toggle").performClick()
        }
    }
}
