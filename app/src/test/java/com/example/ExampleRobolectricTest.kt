package com.example

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
    fun readStringFromContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("BeamRemote", appName)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun connectTvAndNavigateToRemote_compactAndFull_doesNotCrash() {
        // Start on empty Remote -> navigate to Devices
        composeRule.waitUntilExactlyOneExists(hasTestTag("empty_go_to_devices_btn"), timeoutMillis = 5000)
        composeRule.onNodeWithTag("empty_go_to_devices_btn").performClick()

        // Wait for Devices screen and open New Profile sheet
        composeRule.waitUntilExactlyOneExists(hasText("Create Custom Profile Manually"), timeoutMillis = 5000)
        composeRule.onNodeWithText("Create Custom Profile Manually").performClick()

        composeRule.waitUntilExactlyOneExists(hasTestTag("profile_name_input"), timeoutMillis = 5000)
        composeRule.onNodeWithTag("profile_name_input").performTextInput("Living Room TV")
        composeRule.onNodeWithTag("profile_ip_input").performTextInput("192.168.1.55")
        composeRule.onNodeWithTag("save_profile_confirm_btn").performScrollTo().performClick()

        // Wait for sheet to close and profile to persist
        composeRule.waitUntilDoesNotExist(hasTestTag("profile_name_input"), timeoutMillis = 5000)
        composeRule.waitForIdle()

        // Navigate back to Remote via bottom bar
        composeRule.onNodeWithTag("nav_remote").performClick()
        composeRule.waitForIdle()

        // Verify Compact mode rendered
        composeRule.waitUntilExactlyOneExists(hasTestTag("profile_switcher_button"), timeoutMillis = 5000)
        composeRule.waitUntilExactlyOneExists(hasTestTag("action_btn_power"), timeoutMillis = 5000)
        composeRule.onNodeWithTag("action_btn_ok").assertExists()

        // Click remote buttons in Compact mode
        composeRule.onNodeWithTag("action_btn_power").performClick()
        composeRule.onNodeWithTag("action_btn_dpad_up").performClick()
        composeRule.onNodeWithTag("action_btn_vol_up").performClick()
        composeRule.waitForIdle()

        // Open and close Text Input sheet
        composeRule.onNodeWithTag("open_keyboard_btn").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Send Text to Living Room TV"), timeoutMillis = 5000)
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitUntilDoesNotExist(hasText("Send Text to Living Room TV"), timeoutMillis = 5000)
        composeRule.waitForIdle()

        // Open and close Custom Mapping sheet
        composeRule.onNodeWithTag("open_mapping_btn").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Button Mappings — Living Room TV"), timeoutMillis = 5000)
        composeRule.onNodeWithTag("close_mapping_sheet_btn").performClick()
        composeRule.waitUntilDoesNotExist(hasText("Button Mappings — Living Room TV"), timeoutMillis = 5000)
        composeRule.waitForIdle()

        // Switch to Full mode, scroll past num_0 so it clears the floating glass bottom bar, click num_0, then switch back to Compact
        composeRule.onNodeWithTag("layout_classic_btn").performClick()
        composeRule.waitUntilExactlyOneExists(hasTestTag("action_btn_num_1"), timeoutMillis = 5000)
        composeRule.onNodeWithTag("action_btn_play_pause").performScrollTo()
        composeRule.onNodeWithTag("action_btn_num_0").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("layout_compact_btn").performScrollTo().performClick()
        composeRule.waitUntilExactlyOneExists(hasTestTag("action_btn_power"), timeoutMillis = 5000)
        composeRule.waitForIdle()

        // Open and close Connection Doctor sheet
        composeRule.onNodeWithTag("header_doctor_btn").performScrollTo().performClick()
        composeRule.waitUntilExactlyOneExists(hasTestTag("connection_doctor_sheet"), timeoutMillis = 5000)
        composeRule.waitUntilExactlyOneExists(hasText("Close Doctor"), timeoutMillis = 5000)
        composeRule.onNodeWithText("Close Doctor").performClick()
        composeRule.waitUntilDoesNotExist(hasTestTag("connection_doctor_sheet"), timeoutMillis = 5000)
        composeRule.waitForIdle()

        // Navigate to Trackpad, verify surface and speed selector render cleanly
        composeRule.onNodeWithTag("nav_trackpad").performClick()
        composeRule.waitUntilExactlyOneExists(hasTestTag("trackpad_surface"), timeoutMillis = 5000)
        composeRule.onNodeWithTag("trackpad_speed_turbo").performClick()
        composeRule.onNodeWithTag("trackpad_speed_fast").performClick()
        composeRule.waitForIdle()

        // Navigate back to Devices and verify saved profile count updated
        composeRule.onNodeWithTag("nav_devices").performClick()
        composeRule.waitUntilExactlyOneExists(hasTestTag("scan_wifi_btn"), timeoutMillis = 5000)
        composeRule.waitUntilExactlyOneExists(hasText("Saved Remote Profiles (1)"), timeoutMillis = 5000)
        composeRule.waitForIdle()
    }
}
