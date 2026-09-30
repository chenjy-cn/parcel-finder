package com.example.parcelfinder

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.parcelfinder.ui.camera.CameraDebugDock
import org.junit.Rule
import org.junit.Test

class CameraDebugDockAndroidTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun debugDockStartsCollapsedAndCanBeClosedWhileRecording() {
        composeRule.setContent {
            MaterialTheme {
                CameraDebugDock(enabled = true, benchmarkActive = true) {
                    Text("Tools", modifier = Modifier.testTag("dock_test_content"))
                }
            }
        }
        composeRule.onNodeWithTag("dock_test_content").assertDoesNotExist()
        composeRule.onNodeWithText("调试 · 记录中").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_debug_toggle").performClick()
        composeRule.onNodeWithTag("dock_test_content").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_debug_toggle").performClick()
        composeRule.onNodeWithTag("dock_test_content").assertDoesNotExist()
        composeRule.onNodeWithText("调试 · 记录中").assertIsDisplayed()
    }

    @Test fun releaseGateHidesBothEntryAndTools() {
        composeRule.setContent {
            MaterialTheme {
                CameraDebugDock(enabled = false, benchmarkActive = false) {
                    error("Release must not compose development tools")
                }
            }
        }
        composeRule.onNodeWithTag("camera_debug_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_debug_panel").assertDoesNotExist()
    }
}
