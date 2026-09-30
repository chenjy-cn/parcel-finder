package com.example.parcelfinder

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.parcelfinder.domain.pickup.SearchTarget
import com.example.parcelfinder.domain.pickup.TargetAddResult
import com.example.parcelfinder.ui.home.HomeScreen
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Compiled for Phase 12B; IME pixel behavior still requires manual device verification. */
class HomeChineseUxAndroidTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun addButtonMatchesInputAndBottomSecondaryButtonWidthAndHeight() {
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    pickupCode = "", targets = emptyList(), onPickupCodeChange = {},
                    onAddTarget = { TargetAddResult.EMPTY }, onRemoveTarget = {},
                    onStartSearching = { false }, onStartPhotoSearching = { true },
                )
            }
        }
        val input = composeRule.onNodeWithTag("pickup_code_input").getUnclippedBoundsInRoot()
        val add = composeRule.onNodeWithTag("add_target").getUnclippedBoundsInRoot()
        val secondary = composeRule.onNodeWithTag("photo_search_button").getUnclippedBoundsInRoot()
        assertEquals(input.left, add.left)
        assertEquals(input.right, add.right)
        assertEquals(secondary.left, add.left)
        assertEquals(secondary.right, add.right)
        assertEquals(secondary.bottom - secondary.top, add.bottom - add.top)
    }

    @Test fun emptyHomeExplainsHowToStartAndKeepsImportAvailable() {
        var importClicks = 0
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    pickupCode = "",
                    targets = emptyList(),
                    onPickupCodeChange = {},
                    onAddTarget = { TargetAddResult.EMPTY },
                    onRemoveTarget = {},
                    onStartSearching = { false },
                    onStartPhotoSearching = { importClicks++; true },
                )
            }
        }
        composeRule.onNodeWithTag("home_empty_targets").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_search_button").performClick()
        assertEquals(1, importClicks)
    }

    @Test fun primaryActionsStayInLayoutWithFocusedInputAndTwentyTargets() {
        val input = mutableStateOf("")
        var cameraClicks = 0
        var importClicks = 0
        val targets = (1..20).map { index ->
            val code = (1000 + index).toString()
            SearchTarget(id = code, code = code)
        }
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    pickupCode = input.value,
                    targets = targets,
                    onPickupCodeChange = { input.value = it },
                    onAddTarget = { TargetAddResult.DUPLICATE },
                    onRemoveTarget = {},
                    onStartSearching = { cameraClicks++; true },
                    onStartPhotoSearching = { importClicks++; true },
                )
            }
        }
        composeRule.onNodeWithTag("pickup_code_input").performClick()
        composeRule.onNodeWithTag("pickup_code_input").performTextInput("2432")
        composeRule.onNodeWithText("待找取件码（20/20）").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_search_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("photo_search_button").assertIsDisplayed().performClick()
        assertEquals(1, cameraClicks)
        assertEquals(1, importClicks)
    }

    @Test fun chineseActionsAndDuplicateMessageAreVisible() {
        val input = mutableStateOf("2432")
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    pickupCode = input.value,
                    targets = listOf(SearchTarget("2432", "2432", shelfHint = "F102")),
                    onPickupCodeChange = { input.value = it },
                    onAddTarget = { TargetAddResult.DUPLICATE },
                    onRemoveTarget = {},
                    onStartSearching = { true },
                    onStartPhotoSearching = { true },
                )
            }
        }
        composeRule.onNodeWithText("快递找件").assertIsDisplayed()
        composeRule.onNodeWithText("F102 · 2432").assertIsDisplayed()
        composeRule.onNodeWithTag("add_target").performClick()
        composeRule.onNodeWithText("该取件码已添加").assertIsDisplayed()
        composeRule.onNodeWithText("摄像头找件").assertIsDisplayed()
        composeRule.onNodeWithText("从截图导入").assertIsDisplayed()
    }

    @Test fun maxTargetsMessageIsChineseAndActionsRemainAvailable() {
        composeRule.setContent {
            MaterialTheme {
                HomeScreen(
                    pickupCode = "9999",
                    targets = (1..20).map { SearchTarget(it.toString(), it.toString()) },
                    onPickupCodeChange = {},
                    onAddTarget = { TargetAddResult.LIMIT_REACHED },
                    onRemoveTarget = {},
                    onStartSearching = { true },
                    onStartPhotoSearching = { true },
                )
            }
        }
        composeRule.onNodeWithTag("add_target").performClick()
        composeRule.onNodeWithText("最多添加 20 个取件码").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_search_button").assertIsDisplayed()
    }

    @Test fun formalCameraAndImportResourcesAreChinese() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("正在寻找 2 个取件码", context.getString(R.string.camera_searching_count, 2))
        assertEquals("已全部找到（2/2）", context.getString(R.string.camera_all_found, 2, 2))
        assertEquals("相机：画面正常", context.getString(R.string.camera_status_streaming))
        assertEquals("导入截图", context.getString(R.string.photo_title))
        assertEquals("无法打开分享的图片", context.getString(R.string.photo_shared_image_error))
    }
}
