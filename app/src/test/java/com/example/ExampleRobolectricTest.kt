package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches Mobile CAD`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Mobile CAD", context.getString(R.string.app_name))
    }

    @Test
    fun `home screen renders and navigates to new drawing workspace`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mobile CAD").assertIsDisplayed()
        composeRule.onNodeWithTag("new_drawing_button").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("cad_drawing_canvas").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("cad_drawing_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("command_line_input").assertIsDisplayed()
    }

    @Test
    fun `workspace toggles computer mode classic desktop view and exits back to mobile view`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_drawing_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("computer_mode_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("computer_mode_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("computer_mode_workspace").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("classic_menu_file").assertIsDisplayed()
        composeRule.onNodeWithTag("classic_menu_draw").assertIsDisplayed()
        composeRule.onNodeWithTag("classic_menu_modify").assertIsDisplayed()
        composeRule.onNodeWithTag("cad_drawing_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("computer_mode_exit_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("computer_mode_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("computer_mode_btn").assertIsDisplayed()
    }

    @Test
    fun `home screen creates new dwg drawing and displays DWG format badge in workspace`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_dwg_button").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("cad_drawing_canvas").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("DWG • 0 entities • Layer: 0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cad_drawing_canvas").assertIsDisplayed()
        composeRule.onNodeWithText("DWG • 0 entities • Layer: 0").assertIsDisplayed()
    }
}
