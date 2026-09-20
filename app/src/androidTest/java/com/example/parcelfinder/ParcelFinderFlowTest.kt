package com.example.parcelfinder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class ParcelFinderFlowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun pickupCodeCanBeEnteredAndSearchScreenCanBeClosed() {
        composeRule.onNodeWithTag("pickup_code_input").performTextInput("2432")
        composeRule.onNodeWithText("Start Searching").performClick()

        composeRule.onNodeWithText("Searching for:").assertIsDisplayed()
        composeRule.onNodeWithText("2432").assertIsDisplayed()

        composeRule.onNodeWithText("Back").performClick()
        composeRule.onNodeWithText("Parcel Finder").assertIsDisplayed()
    }
}
