package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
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
        composeRule.waitUntil(timeoutMillis = 10000) {
            composeRule.onAllNodesWithTag("computer_mode_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("computer_mode_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 10000) {
            composeRule.onAllNodesWithTag("computer_mode_workspace").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("classic_menu_file").assertIsDisplayed()
        composeRule.onNodeWithTag("classic_menu_draw").assertIsDisplayed()
        composeRule.onNodeWithTag("classic_menu_modify").assertIsDisplayed()
        composeRule.onNodeWithTag("cad_drawing_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("computer_mode_exit_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 10000) {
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

    @Test
    fun `canvas dynamic input hud opens quick editor and commits exact geometry`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_drawing_button").performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("command_line_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Start LINE and anchor first vertex at 0,0 via command line
        composeRule.onNodeWithTag("command_line_input").performTextReplacement("L")
        composeRule.onNodeWithTag("command_line_send_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("command_line_input").performTextReplacement("0,0")
        composeRule.onNodeWithTag("command_line_send_btn").performClick()
        composeRule.waitForIdle()

        // Tap floating Canvas Dynamic Input HUD to open inline Polar/Delta Quick Editor
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("canvas_dynamic_input_hud").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("canvas_dynamic_input_hud").performClick()
        composeRule.waitUntil(timeoutMillis = 4000) {
            composeRule.onAllNodesWithTag("dynamic_input_editor").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dynamic_input_primary_field").performTextReplacement("120")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dynamic_input_secondary_field").performTextReplacement("0")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dynamic_input_apply_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 4000) {
            composeRule.onAllNodesWithTag("dynamic_input_editor").fetchSemanticsNodes().isEmpty()
        }

        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithText("1 entities", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("1 entities", substring = true).assertIsDisplayed()
    }

    @Test
    fun `home screen filters drawings via search creates engineering template and opens plot preview`() {
        composeRule.waitForIdle()
        // Scroll to Recent Drawings search bar, sort by Name, and filter for Spur_Gear_Assembly
        composeRule.onNodeWithTag("home_scroll_list").performScrollToNode(hasTestTag("home_search_input"))
        composeRule.onNodeWithTag("home_sort_name").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_search_input").performScrollTo().performTextReplacement("Gear")
        composeRule.waitUntil(timeoutMillis = 10000) {
            runCatching {
                composeRule.onNodeWithTag("home_scroll_list")
                    .performScrollToNode(hasText("Spur_Gear_Assembly", substring = true))
            }.isSuccess
        }
        composeRule.onNodeWithText("Spur_Gear_Assembly", substring = true).assertIsDisplayed()

        // Scroll back to action grid and create a new project from the Spur Gear engineering template
        composeRule.onNodeWithTag("home_scroll_list").performScrollToNode(hasTestTag("new_project_button"))
        composeRule.onNodeWithTag("new_project_button").performClick()
        composeRule.waitUntil(timeoutMillis = 4000) {
            composeRule.onAllNodesWithTag("create_template_mech_gear").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("create_template_mech_gear").performClick()
        composeRule.onNodeWithTag("confirm_create_project_btn").performClick()

        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("cad_drawing_canvas").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("command_line_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Launch Plot Preview via CLI "PRE" and verify Print + Monochrome toggle buttons
        composeRule.onNodeWithTag("command_line_input").performTextReplacement("PRE")
        composeRule.onNodeWithTag("command_line_send_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 6000) {
            composeRule.onAllNodesWithTag("plot_preview_overlay").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("plot_preview_mono_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("plot_preview_paper_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("plot_preview_print_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("close_plot_preview_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 4000) {
            composeRule.onAllNodesWithTag("plot_preview_overlay").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun `workspace switches cleanly between mobile tablet and desktop preview modes during phone session`() {
        composeRule.waitForIdle()
        // Home starts in Mobile mode with 3-mode screen preview selector visible
        composeRule.onNodeWithTag("home_mode_mobile_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("home_mode_tablet_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("home_mode_desktop_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen_size_badge").assertIsDisplayed()

        // Enter workspace in default Mobile mode
        composeRule.onNodeWithTag("new_drawing_button").performClick()
        composeRule.waitUntil(timeoutMillis = 8000) {
            composeRule.onAllNodesWithTag("view_mode_tablet_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tablet_rail_draw_line").assertDoesNotExist()

        // Switch to Tablet Mode on Android mobile -> verify scaled Tablet rails & rotate button appear
        composeRule.onNodeWithTag("view_mode_tablet_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 8000) {
            composeRule.onAllNodesWithTag("tablet_rail_draw_line").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tablet_rail_draw_line").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_rail_mod_move").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_rail_dim_dimlinear").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_rotate_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_screen_size_badge").assertIsDisplayed()

        // Switch from Tablet Mode -> Desktop Mode -> verify screen badge & Tablet/Mobile exit pills
        composeRule.onNodeWithTag("computer_mode_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 8000) {
            composeRule.onAllNodesWithTag("computer_mode_workspace").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("computer_screen_size_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("computer_to_tablet_btn").assertIsDisplayed().performClick()

        // Back to Tablet Mode
        composeRule.waitUntil(timeoutMillis = 8000) {
            composeRule.onAllNodesWithTag("tablet_rail_draw_line").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Switch back to Mobile Mode -> Tablet side rails collapse away
        composeRule.onNodeWithTag("view_mode_mobile_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 8000) {
            composeRule.onAllNodesWithTag("tablet_rail_draw_line").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("cad_drawing_canvas").assertIsDisplayed()
    }
}
