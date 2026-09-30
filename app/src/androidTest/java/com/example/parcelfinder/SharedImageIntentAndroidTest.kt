package com.example.parcelfinder

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

/** Compiled in Phase 11B; connectedAndroidTest is intentionally not run on the P40 Pro. */
class SharedImageIntentAndroidTest {
    @get:Rule val composeRule = createEmptyComposeRule()

    @Test fun coldStartImageShareOpensImportAndHandlesUnreadableUri() {
        ActivityScenario.launch<MainActivity>(sharedIntent()).use {
            composeRule.onNodeWithText("Import Screenshot").assertIsDisplayed()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Unable to open shared image").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Choose another screenshot").assertIsDisplayed()
        }
    }

    @Test fun newIntentWhileActivityIsAliveOpensImport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            context.startActivity(sharedIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            composeRule.onNodeWithText("Import Screenshot").assertIsDisplayed()
        }
    }

    @Test fun multipleShareWithUnreadableUrisShowsRecoverableError() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND_MULTIPLE
            type = "image/png"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(
                Uri.parse("content://example.invalid/one"),
                Uri.parse("content://example.invalid/two"),
            ))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.onNodeWithText("Import Screenshot").assertIsDisplayed()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Unable to open shared images")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun sharedIntent(): Intent {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://example.invalid/unreadable"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
