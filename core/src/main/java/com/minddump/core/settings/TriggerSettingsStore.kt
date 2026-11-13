package com.minddump.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 单例设置仓库（anzhuo：DataStore 实现；主仓为 Room `trigger_settings` 单行表）。
 * 字段集与主仓 DB v24 对齐（19 号 T9 瘦身版）：FNS 设置组随同步模块删除，
 * 新增 `volumeKeyKeyboardThresholdMs`（T_kb）。
 */
@Singleton
class TriggerSettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settingsFlow: Flow<TriggerSettings> = dataStore.data.map { prefs ->
        prefs.toTriggerSettings()
    }

    /** 一次性读取当前设置快照（供同步调用方，如 DI 的 shouldAutoCleanupImages）。 */
    suspend fun snapshot(): TriggerSettings = dataStore.data.first().toTriggerSettings()

    suspend fun setVolumeTriggerEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[IS_VOLUME_TRIGGER_ENABLED] = enabled
        }
    }

    suspend fun setLongPressThresholdMs(thresholdMs: Long) {
        val normalized = thresholdMs.coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS)
        dataStore.edit { prefs ->
            prefs[LONG_PRESS_THRESHOLD_MS] = normalized
        }
    }

    suspend fun setVolumeTriggerKey(triggerKey: VolumeTriggerKey) {
        dataStore.edit { prefs ->
            prefs[VOLUME_TRIGGER_KEY] = triggerKey.dbValue
        }
    }

    suspend fun setVolumeHoldAutorecordArmMs(armMs: Long) {
        val normalized = armMs.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS)
        dataStore.edit { prefs ->
            prefs[VOLUME_HOLD_AUTORECORD_ARM_MS] = normalized
        }
    }

    suspend fun setKeyboardThresholdMs(thresholdMs: Long) {
        val normalized = thresholdMs.coerceIn(
            MIN_VOLUME_KEY_KEYBOARD_THRESHOLD_MS,
            MAX_VOLUME_KEY_KEYBOARD_THRESHOLD_MS,
        )
        dataStore.edit { prefs ->
            prefs[VOLUME_KEY_KEYBOARD_THRESHOLD_MS] = normalized
        }
    }

    suspend fun setAutoCleanupImages(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[AUTO_CLEANUP_IMAGES] = enabled
        }
    }

    suspend fun setShowSmartSidebarHandle(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[SHOW_SMART_SIDEBAR_HANDLE] = enabled
        }
    }

    /**
     * JSON 通道（getSettings/updateSettings 契约，03 号变更记录）。
     * v24 瘦身：仅热字段，无 FNS 同步组。
     */
    suspend fun updateSettings(json: String) {
        dataStore.edit { prefs ->
            val overrides = JSONObject(json)
            if (overrides.has("isVolumeTriggerEnabled")) {
                prefs[IS_VOLUME_TRIGGER_ENABLED] = overrides.getBoolean("isVolumeTriggerEnabled")
            }
            if (overrides.has("longPressThresholdMs")) {
                prefs[LONG_PRESS_THRESHOLD_MS] = overrides.getLong("longPressThresholdMs")
                    .coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS)
            }
            if (overrides.has("volumeTriggerKey")) {
                prefs[VOLUME_TRIGGER_KEY] = overrides.getString("volumeTriggerKey")
            }
            if (overrides.has("volumeHoldAutorecordArmMs")) {
                prefs[VOLUME_HOLD_AUTORECORD_ARM_MS] = overrides.getLong("volumeHoldAutorecordArmMs")
                    .coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS)
            }
            if (overrides.has("volumeKeyKeyboardThresholdMs")) {
                prefs[VOLUME_KEY_KEYBOARD_THRESHOLD_MS] = overrides.getLong("volumeKeyKeyboardThresholdMs")
                    .coerceIn(MIN_VOLUME_KEY_KEYBOARD_THRESHOLD_MS, MAX_VOLUME_KEY_KEYBOARD_THRESHOLD_MS)
            }
            if (overrides.has("autoCleanupImages")) {
                prefs[AUTO_CLEANUP_IMAGES] = overrides.getBoolean("autoCleanupImages")
            }
            if (overrides.has("showSmartSidebarHandle")) {
                prefs[SHOW_SMART_SIDEBAR_HANDLE] = overrides.getBoolean("showSmartSidebarHandle")
            }
        }
    }
}

private val IS_VOLUME_TRIGGER_ENABLED = booleanPreferencesKey("isVolumeTriggerEnabled")
private val LONG_PRESS_THRESHOLD_MS = longPreferencesKey("longPressThresholdMs")
private val VOLUME_TRIGGER_KEY = stringPreferencesKey("volumeTriggerKey")
private val VOLUME_HOLD_AUTORECORD_ARM_MS = longPreferencesKey("volumeHoldAutorecordArmMs")
private val VOLUME_KEY_KEYBOARD_THRESHOLD_MS = longPreferencesKey("volumeKeyKeyboardThresholdMs")
private val AUTO_CLEANUP_IMAGES = booleanPreferencesKey("autoCleanupImages")
private val SHOW_SMART_SIDEBAR_HANDLE = booleanPreferencesKey("showSmartSidebarHandle")

private fun Preferences.toTriggerSettings(): TriggerSettings = TriggerSettings(
    isVolumeTriggerEnabled = this[IS_VOLUME_TRIGGER_ENABLED] ?: false,
    longPressThresholdMs = (this[LONG_PRESS_THRESHOLD_MS] ?: DEFAULT_LONG_PRESS_THRESHOLD_MS)
        .coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS),
    volumeTriggerKey = this[VOLUME_TRIGGER_KEY]?.let { VolumeTriggerKey.fromDbValue(it) }
        ?: VolumeTriggerKey.VOLUME_DOWN,
    volumeHoldAutorecordArmMs = (this[VOLUME_HOLD_AUTORECORD_ARM_MS]
        ?: DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS)
        .coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
    volumeKeyKeyboardThresholdMs = (this[VOLUME_KEY_KEYBOARD_THRESHOLD_MS]
        ?: DEFAULT_VOLUME_KEY_KEYBOARD_THRESHOLD_MS)
        .coerceIn(MIN_VOLUME_KEY_KEYBOARD_THRESHOLD_MS, MAX_VOLUME_KEY_KEYBOARD_THRESHOLD_MS),
    autoCleanupImages = this[AUTO_CLEANUP_IMAGES] ?: true,
    showSmartSidebarHandle = this[SHOW_SMART_SIDEBAR_HANDLE] ?: false,
)
