package com.example.minddump.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val SETTINGS_DATASTORE_NAME = "trigger_settings"
private val Context.triggerSettingsDataStore by preferencesDataStore(name = SETTINGS_DATASTORE_NAME)

data class TriggerSettings(
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS
)

const val DEFAULT_LONG_PRESS_THRESHOLD_MS = 650L
const val MIN_LONG_PRESS_THRESHOLD_MS = 50L
const val MAX_LONG_PRESS_THRESHOLD_MS = 2_000L

class TriggerSettingsStore(
    private val context: Context
) {
    private object Keys {
        val VolumeTriggerEnabled: Preferences.Key<Boolean> = booleanPreferencesKey("is_volume_trigger_enabled")
        val LongPressThresholdMs: Preferences.Key<Long> = longPreferencesKey("long_press_threshold_ms")
    }

    val settingsFlow: Flow<TriggerSettings> = context.triggerSettingsDataStore.data.map { preferences ->
        TriggerSettings(
            isVolumeTriggerEnabled = preferences[Keys.VolumeTriggerEnabled] ?: false,
            longPressThresholdMs = (
                preferences[Keys.LongPressThresholdMs] ?: DEFAULT_LONG_PRESS_THRESHOLD_MS
                ).coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS)
        )
    }

    suspend fun setVolumeTriggerEnabled(enabled: Boolean) {
        context.triggerSettingsDataStore.edit { preferences ->
            preferences[Keys.VolumeTriggerEnabled] = enabled
        }
    }

    suspend fun setLongPressThresholdMs(thresholdMs: Long) {
        context.triggerSettingsDataStore.edit { preferences ->
            preferences[Keys.LongPressThresholdMs] =
                thresholdMs.coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS)
        }
    }
}
