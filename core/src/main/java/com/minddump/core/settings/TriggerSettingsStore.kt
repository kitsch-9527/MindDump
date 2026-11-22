package com.minddump.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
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

    /** 智能侧边栏布局（21 号 §3.4）：侧边 / 把手垂直位；面板宽高自适应。 */
    suspend fun setSmartSidebarSide(side: String) {
        dataStore.edit { prefs ->
            prefs[SMART_SIDEBAR_SIDE] = coerceSmartSidebarSide(side)
        }
    }

    suspend fun setSmartSidebarHandleYPct(pct: Float) {
        dataStore.edit { prefs ->
            prefs[SMART_SIDEBAR_HANDLE_Y_PCT] = coerceSmartSidebarHandleYPct(pct).toDouble()
        }
    }

    /** 把手外观（23 号 §12.10：参考 ColorOS 浮标设置）：显示模式 / 大小缩放 / 透明度。 */
    suspend fun setHandleDisplayMode(mode: String) {
        dataStore.edit { prefs ->
            prefs[HANDLE_DISPLAY_MODE] = coerceHandleDisplayMode(mode)
        }
    }

    suspend fun setHandleSizeScale(scale: Float) {
        dataStore.edit { prefs ->
            prefs[HANDLE_SIZE_SCALE] = coerceHandleSizeScale(scale).toDouble()
        }
    }

    suspend fun setHandleOpacity(alpha: Float) {
        dataStore.edit { prefs ->
            prefs[HANDLE_OPACITY] = coerceHandleOpacity(alpha).toDouble()
        }
    }

    /** 外观：全局玻璃透明度（coerce 0.30–1.00；R-07 单源，写入后原生与 SPA 热生效）。 */
    suspend fun setGlassAlpha(alpha: Float) {
        val normalized = coerceGlassAlpha(alpha)
        dataStore.edit { prefs ->
            prefs[GLASS_ALPHA] = normalized.toDouble()
        }
    }

    /** 外观：主题（auto|light|dark；非法值回 auto）。 */
    suspend fun setTheme(theme: String) {
        val normalized = coerceTheme(theme)
        dataStore.edit { prefs ->
            prefs[THEME] = normalized
        }
    }

    /** 外观：新建胶囊默认类型（五色语义；非法值回 BLUE）。 */
    suspend fun setDefaultCapsuleType(type: String) {
        val normalized = coerceDefaultCapsuleType(type)
        dataStore.edit { prefs ->
            prefs[DEFAULT_CAPSULE_TYPE_KEY] = normalized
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
            if (overrides.has("smartSidebarSide") && !overrides.isNull("smartSidebarSide")) {
                prefs[SMART_SIDEBAR_SIDE] = coerceSmartSidebarSide(overrides.optString("smartSidebarSide"))
            }
            if (overrides.has("smartSidebarHandleYPct") && !overrides.isNull("smartSidebarHandleYPct")) {
                prefs[SMART_SIDEBAR_HANDLE_Y_PCT] =
                    coerceSmartSidebarHandleYPct(overrides.getDouble("smartSidebarHandleYPct").toFloat()).toDouble()
            }
            if (overrides.has("handleDisplayMode") && !overrides.isNull("handleDisplayMode")) {
                prefs[HANDLE_DISPLAY_MODE] = coerceHandleDisplayMode(overrides.optString("handleDisplayMode"))
            }
            if (overrides.has("handleSizeScale") && !overrides.isNull("handleSizeScale")) {
                prefs[HANDLE_SIZE_SCALE] =
                    coerceHandleSizeScale(overrides.getDouble("handleSizeScale").toFloat()).toDouble()
            }
            if (overrides.has("handleOpacity") && !overrides.isNull("handleOpacity")) {
                prefs[HANDLE_OPACITY] =
                    coerceHandleOpacity(overrides.getDouble("handleOpacity").toFloat()).toDouble()
            }
            if (overrides.has("glassAlpha") && !overrides.isNull("glassAlpha")) {
                prefs[GLASS_ALPHA] = coerceGlassAlpha(overrides.getDouble("glassAlpha").toFloat()).toDouble()
            }
            if (overrides.has("theme") && !overrides.isNull("theme")) {
                prefs[THEME] = coerceTheme(overrides.optString("theme"))
            }
            if (overrides.has("defaultCapsuleType") && !overrides.isNull("defaultCapsuleType")) {
                prefs[DEFAULT_CAPSULE_TYPE_KEY] = coerceDefaultCapsuleType(overrides.optString("defaultCapsuleType"))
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
private val SMART_SIDEBAR_SIDE = stringPreferencesKey("smartSidebarSide")
private val SMART_SIDEBAR_HANDLE_Y_PCT = doublePreferencesKey("smartSidebarHandleYPct")
private val HANDLE_DISPLAY_MODE = stringPreferencesKey("handleDisplayMode")
private val HANDLE_SIZE_SCALE = doublePreferencesKey("handleSizeScale")
private val HANDLE_OPACITY = doublePreferencesKey("handleOpacity")
private val GLASS_ALPHA = doublePreferencesKey("glassAlpha")
private val THEME = stringPreferencesKey("theme")
private val DEFAULT_CAPSULE_TYPE_KEY = stringPreferencesKey("defaultCapsuleType")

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
    smartSidebarSide = coerceSmartSidebarSide(this[SMART_SIDEBAR_SIDE]),
    smartSidebarHandleYPct =
        coerceSmartSidebarHandleYPct((this[SMART_SIDEBAR_HANDLE_Y_PCT] ?: DEFAULT_SMART_SIDEBAR_HANDLE_Y_PCT.toDouble()).toFloat()),
    handleDisplayMode = coerceHandleDisplayMode(this[HANDLE_DISPLAY_MODE]),
    handleSizeScale = coerceHandleSizeScale((this[HANDLE_SIZE_SCALE] ?: DEFAULT_HANDLE_SIZE_SCALE.toDouble()).toFloat()),
    handleOpacity = coerceHandleOpacity((this[HANDLE_OPACITY] ?: DEFAULT_HANDLE_OPACITY.toDouble()).toFloat()),
    glassAlpha = coerceGlassAlpha((this[GLASS_ALPHA] ?: DEFAULT_GLASS_ALPHA.toDouble()).toFloat()),
    theme = coerceTheme(this[THEME]),
    defaultCapsuleType = coerceDefaultCapsuleType(this[DEFAULT_CAPSULE_TYPE_KEY]),
)
