package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.TrackpadSpeed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "beam_remote_prefs")

data class AppUserSettings(
    val activeProfileId: Long = -1L,
    val hapticsEnabled: Boolean = true,
    val showUnsupportedActions: Boolean = true,
    val useDynamicColors: Boolean = false,
    val useLiquidGlass: Boolean = true,
    val trackpadSpeed: TrackpadSpeed = TrackpadSpeed.FAST
)

class AppPreferencesDataStore(private val context: Context) {
    private object Keys {
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SHOW_UNSUPPORTED = booleanPreferencesKey("show_unsupported_actions")
        val USE_DYNAMIC_COLORS = booleanPreferencesKey("use_dynamic_colors")
        val USE_LIQUID_GLASS = booleanPreferencesKey("use_liquid_glass")
        val TRACKPAD_SPEED = stringPreferencesKey("trackpad_speed")
    }

    val settings: Flow<AppUserSettings> = context.dataStore.data.map { prefs ->
        val speedName = prefs[Keys.TRACKPAD_SPEED]
        val speed = TrackpadSpeed.entries.firstOrNull { it.name == speedName } ?: TrackpadSpeed.FAST
        AppUserSettings(
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: -1L,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            showUnsupportedActions = prefs[Keys.SHOW_UNSUPPORTED] ?: true,
            useDynamicColors = prefs[Keys.USE_DYNAMIC_COLORS] ?: false,
            useLiquidGlass = prefs[Keys.USE_LIQUID_GLASS] ?: true,
            trackpadSpeed = speed
        )
    }

    suspend fun setActiveProfileId(id: Long) {
        context.dataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = id }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setShowUnsupportedActions(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_UNSUPPORTED] = show }
    }

    suspend fun setUseDynamicColors(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_DYNAMIC_COLORS] = enabled }
    }

    suspend fun setUseLiquidGlass(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_LIQUID_GLASS] = enabled }
    }

    suspend fun setTrackpadSpeed(speed: TrackpadSpeed) {
        context.dataStore.edit { it[Keys.TRACKPAD_SPEED] = speed.name }
    }
}
