package com.example.parcelfinder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.parcelfinder.domain.pickup.PickupCodeCandidate
import com.example.parcelfinder.ui.photo.CandidateReviewRow
import com.example.parcelfinder.ui.photo.PhotoSearchActions
import com.example.parcelfinder.ui.photo.PhotoSearchLayout
import com.example.parcelfinder.ui.photo.selectedImportCandidates
import com.example.parcelfinder.ui.theme.ParcelFinderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Synthetic 8-image / 11-candidate layout; no OCR, images, phone data or real imports. */
class PhotoSearchFooterAndroidTest {
    @get:Rule val composeRule = createComposeRule()
    private val candidates = (1..11).map {
        val code = (1000 + it).toString()
        PickupCodeCandidate("A1-$code", code, shelfHint = "A1")
    }
    private val selected = mutableStateOf(candidates.map { it.targetCode }.toSet())
    private val imported = mutableStateOf(false)
    private val hasCandidates = mutableStateOf(true)
    private var submitted: List<PickupCodeCandidate>? = null
    private var chooseClicks = 0

    private fun showFixture() {
        composeRule.setContent {
            ParcelFinderTheme {
                PhotoSearchLayout(onBack = {}, actions = {
                    PhotoSearchActions(
                        hasCandidates = hasCandidates.value,
                        imported = imported.value,
                        canAdd = selected.value.isNotEmpty(),
                        onAdd = {
                            submitted = selectedImportCandidates(candidates, selected.value)
                            imported.value = true
                        },
                        onStartCamera = {},
                        onChooseAnother = { chooseClicks++ },
                    )
                }) {
                    Text("已成功处理 8 / 8 张图片")
                    candidates.forEachIndexed { index, candidate ->
                        Box(Modifier.heightIn(min = 88.dp).testTag("fixture_$index")) {
                            CandidateReviewRow(
                                candidate = candidate, selected = candidate.targetCode in selected.value,
                                enabled = !imported.value, shelfConflict = false, debugSource = null,
                                onCheckedChange = { checked ->
                                    selected.value = if (checked) selected.value + candidate.targetCode
                                        else selected.value - candidate.targetCode
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    @Test fun bothActionsStayFixedAtTopMiddleAndBottomAndLastRowClearsFooter() {
        showFixture()
        val original = composeRule.onNodeWithTag("photo_action_area").getUnclippedBoundsInRoot()
        for (index in listOf(0, 5, 10)) {
            composeRule.onNodeWithTag("fixture_$index").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("add_imported_targets").assertIsDisplayed().assertIsEnabled()
            composeRule.onNodeWithTag("photo_change_photo").assertIsDisplayed().assertIsEnabled()
            assertEquals(original, composeRule.onNodeWithTag("photo_action_area").getUnclippedBoundsInRoot())
        }
        val last = composeRule.onNodeWithTag("fixture_10").getUnclippedBoundsInRoot()
        val viewport = composeRule.onNodeWithTag("photo_scroll_content").getUnclippedBoundsInRoot()
        assertTrue(last.top >= viewport.top)
        assertTrue(last.bottom <= original.top)
        val add = composeRule.onNodeWithTag("add_imported_targets").getUnclippedBoundsInRoot()
        val choose = composeRule.onNodeWithTag("photo_change_photo").getUnclippedBoundsInRoot()
        assertEquals(add.left, choose.left)
        assertEquals(add.right, choose.right)
    }

    @Test fun addFromTopIncludesSelectedOffscreenCandidates() {
        showFixture()
        composeRule.onNodeWithTag("fixture_10").assertIsNotDisplayed()
        composeRule.onNodeWithTag("add_imported_targets").performClick()
        composeRule.runOnIdle { assertEquals(candidates, submitted) }
        composeRule.onNodeWithTag("add_imported_targets").assertDoesNotExist()
        composeRule.onNodeWithTag("start_camera_after_import").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_change_photo").assertIsDisplayed()
    }

    @Test fun emptySelectionDisablesVisibleActionAndReselectionRestoresIt() {
        showFixture()
        candidates.indices.forEach { index ->
            composeRule.onNodeWithTag("fixture_$index").performScrollTo()
            composeRule.onNodeWithContentDescription("选择取件码 ${candidates[index].targetCode}，货架 A1").performClick()
        }
        composeRule.onNodeWithTag("add_imported_targets").assertIsDisplayed().assertIsNotEnabled()
        composeRule.runOnIdle { assertEquals(null, submitted) }
        composeRule.onNodeWithContentDescription("选择取件码 ${candidates.last().targetCode}，货架 A1").performClick()
        composeRule.onNodeWithTag("add_imported_targets").assertIsEnabled()
        composeRule.onNodeWithTag("photo_change_photo").performClick()
        composeRule.runOnIdle { assertEquals(1, chooseClicks); assertEquals(null, submitted) }
        composeRule.runOnIdle { hasCandidates.value = false }
        composeRule.onNodeWithTag("add_imported_targets").assertDoesNotExist()
        composeRule.onNodeWithTag("photo_change_photo").assertIsDisplayed()
    }
}
