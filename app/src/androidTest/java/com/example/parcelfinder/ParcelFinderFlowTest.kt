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
        composeRule.onNodeWithText("Start Searching").performClick()

        composeRule.onNodeWithText("Searching for:").assertIsDisplayed()
        composeRule.onNodeWithText("2432").assertIsDisplayed()
        val frameBeforeBackground = waitForCameraFrame()

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForCameraFrame(previousFrameText = frameBeforeBackground)

        composeRule.onNodeWithText("Back").performClick()
        composeRule.onNodeWithText("Parcel Finder").assertIsDisplayed()

        composeRule.onNodeWithText("Start Searching").performClick()
        composeRule.onNodeWithText("Searching for:").assertIsDisplayed()
        waitForCameraFrame()
        composeRule.onNodeWithTag("camera_preview").assertIsDisplayed()
    }

    private fun waitForCameraFrame(previousFrameText: String? = null): String {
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
}
