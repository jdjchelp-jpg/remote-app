package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.data.AppUserSettings
import com.example.model.ActionCategory
import com.example.model.ActionSupport
import com.example.model.DevicePlatform
import com.example.model.RemoteAction
import com.example.model.RemoteProfile
import com.example.model.TrackpadSpeed
import com.example.ui.components.ExpressiveDPadCluster
import com.example.ui.screens.TrackpadScreen
import com.example.ui.viewmodel.BeamRemoteUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GestureInteractionRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun navActions(): List<RemoteAction> = listOf(
        RemoteAction("dpad_up", "Up", ActionCategory.NAVIGATION, "up", ActionSupport.NATIVE, repeatable = true),
        RemoteAction("dpad_down", "Down", ActionCategory.NAVIGATION, "down", ActionSupport.NATIVE, repeatable = true),
        RemoteAction("dpad_left", "Left", ActionCategory.NAVIGATION, "left", ActionSupport.NATIVE, repeatable = true),
        RemoteAction("dpad_right", "Right", ActionCategory.NAVIGATION, "right", ActionSupport.NATIVE, repeatable = true),
        RemoteAction("ok", "OK", ActionCategory.NAVIGATION, "ok", ActionSupport.NATIVE, repeatable = false),
        RemoteAction("back", "Back", ActionCategory.NAVIGATION, "back", ActionSupport.NATIVE, repeatable = false),
        RemoteAction("home", "Home", ActionCategory.NAVIGATION, "home", ActionSupport.NATIVE, repeatable = false),
        RemoteAction("play_pause", "Play / Pause", ActionCategory.MEDIA, "play_pause", ActionSupport.NATIVE, repeatable = false),
        RemoteAction("menu", "Menu", ActionCategory.INPUT_SOURCE, "menu", ActionSupport.NATIVE, repeatable = false)
    )

    @Test
    fun holdingDPadDirections_repeatsContinuously_andTapFiresOnce() {
        val triggered = mutableListOf<String>()
        val actions = navActions().associateBy { it.id }

        composeRule.setContent {
            MaterialTheme {
                ExpressiveDPadCluster(
                    upAction = actions["dpad_up"],
                    downAction = actions["dpad_down"],
                    leftAction = actions["dpad_left"],
                    rightAction = actions["dpad_right"],
                    okAction = actions["ok"],
                    hapticsEnabled = false,
                    onTrigger = { triggered.add(it.id) },
                    diameter = 228.dp
                )
            }
        }
        composeRule.waitForIdle()

        // Quick tap on Left fires exactly once
        composeRule.onNodeWithTag("action_btn_dpad_left").performTouchInput {
            down(center)
            advanceEventTime(50L)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, triggered.count { it == "dpad_left" })

        // Hold on Right repeats multiple times without releasing
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("action_btn_dpad_right").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(550L)
        composeRule.onNodeWithTag("action_btn_dpad_right").performTouchInput {
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        val rightCount = triggered.count { it == "dpad_right" }
        assertTrue("Expected holding Right to repeat >= 3 times, got $rightCount", rightCount >= 3)

        // Hold on Up repeats multiple times
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("action_btn_dpad_up").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.onNodeWithTag("action_btn_dpad_up").performTouchInput {
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue("Expected holding Up to repeat >= 3 times", triggered.count { it == "dpad_up" } >= 3)

        // Hold on Down repeats multiple times
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("action_btn_dpad_down").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(480L)
        composeRule.onNodeWithTag("action_btn_dpad_down").performTouchInput {
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue("Expected holding Down to repeat >= 3 times", triggered.count { it == "dpad_down" } >= 3)
    }

    @Test
    fun trackpadSwipeFastAndHold_triggersMultipleSteps_andTapTriggersOk() {
        val triggered = mutableListOf<String>()
        val actions = navActions()
        val profile = RemoteProfile(
            id = 1L,
            name = "Test TV",
            platform = DevicePlatform.ROKU,
            hostIp = "192.168.1.50",
            port = 8060
        )

        composeRule.setContent {
            MaterialTheme {
                TrackpadScreen(
                    state = BeamRemoteUiState(
                        profiles = listOf(profile),
                        activeProfile = profile,
                        actions = actions,
                        settings = AppUserSettings(
                            hapticsEnabled = false,
                            trackpadSpeed = TrackpadSpeed.TURBO
                        )
                    ),
                    onTriggerAction = { triggered.add(it.id) },
                    onSendText = {},
                    onSelectTrackpadSpeed = {},
                    onNavigateToDevices = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Tap trackpad triggers OK
        composeRule.onNodeWithTag("trackpad_surface").performTouchInput {
            down(center)
            advanceEventTime(40L)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, triggered.count { it == "ok" })

        // Fast horizontal swipe across trackpad + brief hold triggers multiple Right steps
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("trackpad_surface").performTouchInput {
            val start = Offset(left + 20f, centerY)
            down(start)
            moveTo(start + Offset(120f, 0f))
            advanceEventTime(16L)
            moveTo(start + Offset(220f, 0f))
            advanceEventTime(16L)
        }
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.onNodeWithTag("trackpad_surface").performTouchInput {
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        val rightSteps = triggered.count { it == "dpad_right" }
        assertTrue("Expected fast swipe + hold to trigger >= 4 Right steps, got $rightSteps", rightSteps >= 4)
    }
}
