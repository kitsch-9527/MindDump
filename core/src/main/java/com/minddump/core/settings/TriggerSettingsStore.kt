package com.minddump.core.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TriggerSettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settingsFlow: Flow<TriggerSettings> = dataStore.data.map { prefs ->
        TriggerSettings(
            isVolumeTriggerEnabled = prefs[IS_VOLUME_TRIGGER_ENABLED] ?: false,
            longPressThresholdMs = (prefs[LONG_PRESS_THRESHOLD_MS] ?: DEFAULT_LONG_PRESS_THRESHOLD_MS)
                .coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS),
            volumeTriggerKey = prefs[VOLUME_TRIGGER_KEY]?.let { VolumeTriggerKey.fromDbValue(it) }
                ?: VolumeTriggerKey.VOLUME_DOWN,
            volumeHoldAutorecordArmMs = (prefs[VOLUME_HOLD_AUTORECORD_ARM_MS]
                ?: DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS)
                .coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
            autoCleanupImages = prefs[AUTO_CLEANUP_IMAGES] ?: true,
            showSmartSidebarHandle = prefs[SHOW_SMART_SIDEBAR_HANDLE] ?: false,
            enableFnsSync = prefs[ENABLE_FNS_SYNC] ?: false,
            fnsServerUrl = prefs[FNS_SERVER_URL] ?: "",
            fnsVault = prefs[FNS_VAULT] ?: "",
            fnsToken = prefs[FNS_TOKEN] ?: "",
            syncMode = prefs[SYNC_MODE]?.let { FnsSyncMode.fromDbValue(it) }
                ?: FnsSyncMode.REALTIME_WS,
            notePathPrefix = prefs[NOTE_PATH_PREFIX]?.ifBlank { DEFAULT_FNS_NOTE_PATH_PREFIX }
                ?: DEFAULT_FNS_NOTE_PATH_PREFIX,
            fnsClientDeviceName = prefs[FNS_CLIENT_DEVICE_NAME] ?: "",
            fnsAutoSyncOnHomeOpen = prefs[FNS_AUTO_SYNC_ON_HOME_OPEN] ?: false,
            fnsAutoSyncOnEditorOpen = prefs[FNS_AUTO_SYNC_ON_EDITOR_OPEN] ?: false,
            fnsPeriodicSyncIntervalSeconds = (prefs[FNS_PERIODIC_SYNC_INTERVAL_SECONDS]
                ?: MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS)
                .coerceIn(MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS, MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS),
            multiFileFormat = prefs[MULTI_FILE_FORMAT]?.ifBlank { DEFAULT_MULTI_FILE_FORMAT }
                ?: DEFAULT_MULTI_FILE_FORMAT,
            enableTagsInFrontmatter = prefs[ENABLE_TAGS_IN_FRONTMATTER] ?: false,
            useFixedTag = prefs[USE_FIXED_TAG] ?: false,
            fixedTag = prefs[FIXED_TAG] ?: "",
        )
    }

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
            if (overrides.has("autoCleanupImages")) {
                prefs[AUTO_CLEANUP_IMAGES] = overrides.getBoolean("autoCleanupImages")
            }
            if (overrides.has("showSmartSidebarHandle")) {
                prefs[SHOW_SMART_SIDEBAR_HANDLE] = overrides.getBoolean("showSmartSidebarHandle")
            }
            if (overrides.has("enableFnsSync")) {
                prefs[ENABLE_FNS_SYNC] = overrides.getBoolean("enableFnsSync")
            }
            if (overrides.has("fnsServerUrl")) {
                prefs[FNS_SERVER_URL] = overrides.getString("fnsServerUrl")
            }
            if (overrides.has("fnsVault")) {
                prefs[FNS_VAULT] = overrides.getString("fnsVault")
            }
            if (overrides.has("fnsToken")) {
                prefs[FNS_TOKEN] = overrides.getString("fnsToken")
            }
            if (overrides.has("syncMode")) {
                prefs[SYNC_MODE] = overrides.getString("syncMode")
            }
            if (overrides.has("notePathPrefix")) {
                prefs[NOTE_PATH_PREFIX] = overrides.getString("notePathPrefix")
            }
            if (overrides.has("fnsClientDeviceName")) {
                prefs[FNS_CLIENT_DEVICE_NAME] = overrides.getString("fnsClientDeviceName")
            }
            if (overrides.has("fnsAutoSyncOnHomeOpen")) {
                prefs[FNS_AUTO_SYNC_ON_HOME_OPEN] = overrides.getBoolean("fnsAutoSyncOnHomeOpen")
            }
            if (overrides.has("fnsAutoSyncOnEditorOpen")) {
                prefs[FNS_AUTO_SYNC_ON_EDITOR_OPEN] = overrides.getBoolean("fnsAutoSyncOnEditorOpen")
            }
            if (overrides.has("fnsPeriodicSyncIntervalSeconds")) {
                prefs[FNS_PERIODIC_SYNC_INTERVAL_SECONDS] = overrides.getInt("fnsPeriodicSyncIntervalSeconds")
                    .coerceIn(MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS, MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS)
            }
            if (overrides.has("multiFileFormat")) {
                prefs[MULTI_FILE_FORMAT] = overrides.getString("multiFileFormat")
            }
            if (overrides.has("enableTagsInFrontmatter")) {
                prefs[ENABLE_TAGS_IN_FRONTMATTER] = overrides.getBoolean("enableTagsInFrontmatter")
            }
            if (overrides.has("useFixedTag")) {
                prefs[USE_FIXED_TAG] = overrides.getBoolean("useFixedTag")
            }
            if (overrides.has("fixedTag")) {
                prefs[FIXED_TAG] = overrides.getString("fixedTag")
            }
        }
    }
}

private val IS_VOLUME_TRIGGER_ENABLED = booleanPreferencesKey("isVolumeTriggerEnabled")
private val LONG_PRESS_THRESHOLD_MS = longPreferencesKey("longPressThresholdMs")
private val VOLUME_TRIGGER_KEY = stringPreferencesKey("volumeTriggerKey")
private val VOLUME_HOLD_AUTORECORD_ARM_MS = longPreferencesKey("volumeHoldAutorecordArmMs")
private val AUTO_CLEANUP_IMAGES = booleanPreferencesKey("autoCleanupImages")
private val SHOW_SMART_SIDEBAR_HANDLE = booleanPreferencesKey("showSmartSidebarHandle")
private val ENABLE_FNS_SYNC = booleanPreferencesKey("enableFnsSync")
private val FNS_SERVER_URL = stringPreferencesKey("fnsServerUrl")
private val FNS_VAULT = stringPreferencesKey("fnsVault")
private val FNS_TOKEN = stringPreferencesKey("fnsToken")
private val SYNC_MODE = stringPreferencesKey("syncMode")
private val NOTE_PATH_PREFIX = stringPreferencesKey("notePathPrefix")
private val FNS_CLIENT_DEVICE_NAME = stringPreferencesKey("fnsClientDeviceName")
private val FNS_AUTO_SYNC_ON_HOME_OPEN = booleanPreferencesKey("fnsAutoSyncOnHomeOpen")
private val FNS_AUTO_SYNC_ON_EDITOR_OPEN = booleanPreferencesKey("fnsAutoSyncOnEditorOpen")
private val FNS_PERIODIC_SYNC_INTERVAL_SECONDS = intPreferencesKey("fnsPeriodicSyncIntervalSeconds")
private val MULTI_FILE_FORMAT = stringPreferencesKey("multiFileFormat")
private val ENABLE_TAGS_IN_FRONTMATTER = booleanPreferencesKey("enableTagsInFrontmatter")
private val USE_FIXED_TAG = booleanPreferencesKey("useFixedTag")
private val FIXED_TAG = stringPreferencesKey("fixedTag")
