package com.example.protocol

import com.example.model.ActionCategory
import com.example.model.ActionSupport
import com.example.model.DevicePlatform
import com.example.model.RemoteAction
import com.example.model.RemoteProfile

/**
 * Canonical catalog of physical and virtual/optional TV remote actions.
 * Every layout (Compact / Modern and Full Classic) renders from this single command model.
 */
object UnifiedRemoteCatalog {

    data class ActionTemplate(
        val id: String,
        val label: String,
        val category: ActionCategory,
        val iconKey: String,
        val repeatable: Boolean = false,
        val requiresLongPress: Boolean = false,
        val isVirtualOptional: Boolean = false
    )

    val allTemplates: List<ActionTemplate> = listOf(
        // Power
        ActionTemplate("power", "Power", ActionCategory.POWER, "power", requiresLongPress = false),

        // Core Navigation
        ActionTemplate("dpad_up", "Up", ActionCategory.NAVIGATION, "up", repeatable = true),
        ActionTemplate("dpad_down", "Down", ActionCategory.NAVIGATION, "down", repeatable = true),
        ActionTemplate("dpad_left", "Left", ActionCategory.NAVIGATION, "left", repeatable = true),
        ActionTemplate("dpad_right", "Right", ActionCategory.NAVIGATION, "right", repeatable = true),
        ActionTemplate("ok", "OK", ActionCategory.NAVIGATION, "ok"),
        ActionTemplate("back", "Back", ActionCategory.NAVIGATION, "back"),
        ActionTemplate("home", "Home", ActionCategory.NAVIGATION, "home"),
        ActionTemplate("menu", "Menu", ActionCategory.INPUT_SOURCE, "menu"),
        ActionTemplate("exit", "Exit", ActionCategory.INPUT_SOURCE, "exit", isVirtualOptional = true),

        // Volume & Channels
        ActionTemplate("vol_up", "Vol +", ActionCategory.VOLUME_CHANNEL, "vol_up", repeatable = true),
        ActionTemplate("vol_down", "Vol -", ActionCategory.VOLUME_CHANNEL, "vol_down", repeatable = true),
        ActionTemplate("mute", "Mute", ActionCategory.VOLUME_CHANNEL, "mute"),
        ActionTemplate("ch_up", "CH +", ActionCategory.VOLUME_CHANNEL, "ch_up", repeatable = true),
        ActionTemplate("ch_down", "CH -", ActionCategory.VOLUME_CHANNEL, "ch_down", repeatable = true),

        // Media Playback
        ActionTemplate("play_pause", "Play / Pause", ActionCategory.MEDIA, "play_pause"),
        ActionTemplate("rewind", "Rewind", ActionCategory.MEDIA, "rewind", repeatable = true),
        ActionTemplate("fast_forward", "Fast Forward", ActionCategory.MEDIA, "fast_forward", repeatable = true),
        ActionTemplate("stop", "Stop", ActionCategory.MEDIA, "stop"),
        ActionTemplate("prev", "Previous", ActionCategory.MEDIA, "prev"),
        ActionTemplate("next", "Next", ActionCategory.MEDIA, "next"),

        // Source & Optional Virtual TV Buttons
        ActionTemplate("input", "Source", ActionCategory.INPUT_SOURCE, "input"),
        ActionTemplate("guide", "Guide", ActionCategory.SYSTEM_VIRTUAL, "guide", isVirtualOptional = true),
        ActionTemplate("channel_list", "Ch List", ActionCategory.SYSTEM_VIRTUAL, "channel_list", isVirtualOptional = true),
        ActionTemplate("smart_hub", "Smart Hub", ActionCategory.SYSTEM_VIRTUAL, "smart_hub", isVirtualOptional = true),
        ActionTemplate("tools", "Tools", ActionCategory.SYSTEM_VIRTUAL, "tools", isVirtualOptional = true),
        ActionTemplate("info", "Info", ActionCategory.SYSTEM_VIRTUAL, "info", isVirtualOptional = true),
        ActionTemplate("e_manual", "E-Manual", ActionCategory.SYSTEM_VIRTUAL, "e_manual", isVirtualOptional = true),
        ActionTemplate("history", "History", ActionCategory.SYSTEM_VIRTUAL, "history", isVirtualOptional = true),

        // Number Pad
        ActionTemplate("num_1", "1", ActionCategory.NUMPAD, "1"),
        ActionTemplate("num_2", "2", ActionCategory.NUMPAD, "2"),
        ActionTemplate("num_3", "3", ActionCategory.NUMPAD, "3"),
        ActionTemplate("num_4", "4", ActionCategory.NUMPAD, "4"),
        ActionTemplate("num_5", "5", ActionCategory.NUMPAD, "5"),
        ActionTemplate("num_6", "6", ActionCategory.NUMPAD, "6"),
        ActionTemplate("num_7", "7", ActionCategory.NUMPAD, "7"),
        ActionTemplate("num_8", "8", ActionCategory.NUMPAD, "8"),
        ActionTemplate("num_9", "9", ActionCategory.NUMPAD, "9"),
        ActionTemplate("num_0", "0", ActionCategory.NUMPAD, "0"),

        // Colored A/B/C/D Keys
        ActionTemplate("color_red", "A / Red", ActionCategory.COLOR, "color_red", isVirtualOptional = true),
        ActionTemplate("color_green", "B / Green", ActionCategory.COLOR, "color_green", isVirtualOptional = true),
        ActionTemplate("color_yellow", "C / Yellow", ActionCategory.COLOR, "color_yellow", isVirtualOptional = true),
        ActionTemplate("color_blue", "D / Blue", ActionCategory.COLOR, "color_blue", isVirtualOptional = true)
    )

    fun buildActionsForPlatform(
        platform: DevicePlatform,
        profile: RemoteProfile
    ): List<RemoteAction> {
        return allTemplates.map { tpl ->
            val hasCustomMap = profile.customMappings.containsKey(tpl.id)
            val (baseSupport, note) = resolvePlatformSupport(platform, tpl.id)
            val effectiveSupport = if (hasCustomMap) ActionSupport.MAPPED else baseSupport
            val effectiveNote = if (hasCustomMap) {
                "Custom mapped to ${profile.customMappings[tpl.id]}"
            } else {
                note
            }
            RemoteAction(
                id = tpl.id,
                label = tpl.label,
                category = tpl.category,
                iconKey = tpl.iconKey,
                support = effectiveSupport,
                repeatable = tpl.repeatable,
                requiresLongPress = tpl.requiresLongPress,
                mappedNote = effectiveNote
            )
        }
    }

    private fun resolvePlatformSupport(
        platform: DevicePlatform,
        actionId: String
    ): Pair<ActionSupport, String?> {
        if (platform == DevicePlatform.VEGA_OS) {
            return ActionSupport.UNSUPPORTED to "Vega OS experimental: control protocol unverified"
        }

        return when (platform) {
            DevicePlatform.SAMSUNG_LEGACY, DevicePlatform.SAMSUNG_TIZEN -> when (actionId) {
                "history" -> if (platform == DevicePlatform.SAMSUNG_TIZEN) {
                    ActionSupport.MAPPED to "Mapped to KEY_CONTENTS / Recents"
                } else {
                    ActionSupport.UNSUPPORTED to "Not available on J-Series pre-Tizen"
                }
                else -> ActionSupport.NATIVE to null
            }

            DevicePlatform.SONY_BRAVIA -> when (actionId) {
                "smart_hub" -> ActionSupport.MAPPED to "Mapped to Sony Home"
                "e_manual" -> ActionSupport.MAPPED to "Mapped to Sony Help"
                "history" -> ActionSupport.UNSUPPORTED to "Not exposed on Sony IRCC"
                else -> ActionSupport.NATIVE to null
            }

            DevicePlatform.LG_WEBOS -> when (actionId) {
                "smart_hub" -> ActionSupport.MAPPED to "Mapped to webOS Home Launcher"
                "e_manual", "history" -> ActionSupport.UNSUPPORTED to "Not exposed over SSAP"
                else -> ActionSupport.NATIVE to null
            }

            DevicePlatform.VIZIO_SMARTCAST -> when (actionId) {
                "smart_hub" -> ActionSupport.MAPPED to "Mapped to SmartCast WatchFree/Home"
                "e_manual", "tools", "history", "color_red", "color_green", "color_yellow", "color_blue" ->
                    ActionSupport.UNSUPPORTED to "Not exposed on SmartCast API"
                else -> ActionSupport.NATIVE to null
            }

            DevicePlatform.ANDROID_TV, DevicePlatform.FIRE_OS_LAN, DevicePlatform.FIRE_OS_ADB -> when (actionId) {
                "smart_hub" -> ActionSupport.MAPPED to "Mapped to Home"
                "tools", "history" -> ActionSupport.MAPPED to "Mapped to Menu / Settings"
                "e_manual", "channel_list", "color_red", "color_green", "color_yellow", "color_blue" ->
                    ActionSupport.UNSUPPORTED to "TV-only virtual key"
                "input" -> if (platform == DevicePlatform.ANDROID_TV) ActionSupport.NATIVE to null
                    else ActionSupport.UNSUPPORTED to "Streaming stick has no HDMI input switcher"
                else -> ActionSupport.NATIVE to null
            }

            DevicePlatform.ROKU -> when (actionId) {
                "smart_hub" -> ActionSupport.MAPPED to "Mapped to Roku Home"
                "menu" -> ActionSupport.MAPPED to "Mapped to Roku Info/Options (*)"
                "e_manual", "history", "tools", "guide", "channel_list",
                "color_red", "color_green", "color_yellow", "color_blue",
                "num_0", "num_1", "num_2", "num_3", "num_4", "num_5", "num_6", "num_7", "num_8", "num_9" ->
                    ActionSupport.UNSUPPORTED to "Not on Roku ECP standard remote"
                else -> ActionSupport.NATIVE to null
            }

            DevicePlatform.APPLE_TV -> when (actionId) {
                "smart_hub" -> ActionSupport.MAPPED to "Mapped to TV/Home button"
                "power", "vol_up", "vol_down", "mute", "dpad_up", "dpad_down", "dpad_left",
                "dpad_right", "ok", "back", "home", "menu", "play_pause", "rewind", "fast_forward",
                "prev", "next" -> ActionSupport.NATIVE to null
                else -> ActionSupport.UNSUPPORTED to "TV tuner/virtual key not on Apple TV"
            }

            DevicePlatform.IR_BLASTER -> when (actionId) {
                "smart_hub", "e_manual", "history", "tools" -> ActionSupport.UNSUPPORTED to "Requires LAN driver"
                else -> ActionSupport.NATIVE to "NEC / RC6 IR pulse frame"
            }

            DevicePlatform.VEGA_OS -> ActionSupport.UNSUPPORTED to "Vega OS unverified"
        }
    }
}
