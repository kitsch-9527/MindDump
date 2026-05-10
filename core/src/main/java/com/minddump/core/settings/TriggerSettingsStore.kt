package com.minddump.core.settings

import com.minddump.core.data.local.SINGLETON_SETTINGS_ID
import com.minddump.core.data.local.TriggerSettingsDao
import com.minddump.core.data.local.TriggerSettingsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TriggerSettingsStore @Inject constructor(
    private val dao: TriggerSettingsDao,
) {
    val settingsFlow: Flow<TriggerSettings> = dao.observeById(SINGLETON_SETTINGS_ID).map { entity ->
        entity?.toDomain() ?: TriggerSettings()
    }

    /** JSON update — the primary WebView→Native settings channel. */
    suspend fun updateSettings(json: String) {
        withContext(Dispatchers.IO) {
            val overrides = JSONObject(json)
            val current = dao.getById(SINGLETON_SETTINGS_ID)?.toDomain() ?: TriggerSettings()

            val updated = current.copy(
                isVolumeTriggerEnabled = overrides.optBoolean(
                    "isVolumeTriggerEnabled", current.isVolumeTriggerEnabled
                ),
                longPressThresholdMs = overrides.optLong(
                    "longPressThresholdMs", current.longPressThresholdMs
                ).coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS),
                volumeTriggerKey = overrides.optString(
                    "volumeTriggerKey", current.volumeTriggerKey.dbValue
                ).let { VolumeTriggerKey.fromDbValue(it) },
                volumeHoldAutorecordArmMs = overrides.optLong(
                    "volumeHoldAutorecordArmMs", current.volumeHoldAutorecordArmMs
                ).coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
                autoCleanupImages = overrides.optBoolean(
                    "autoCleanupImages", current.autoCleanupImages
                ),
                showSmartSidebarHandle = overrides.optBoolean(
                    "showSmartSidebarHandle", current.showSmartSidebarHandle
                ),
                enableFnsSync = overrides.optBoolean(
                    "enableFnsSync", current.enableFnsSync
                ),
                fnsServerUrl = overrides.optString(
                    "fnsServerUrl", current.fnsServerUrl
                ),
                fnsVault = overrides.optString(
                    "fnsVault", current.fnsVault
                ),
                fnsToken = overrides.optString(
                    "fnsToken", current.fnsToken
                ),
                syncMode = overrides.optString(
                    "syncMode", current.syncMode.dbValue
                ).let { FnsSyncMode.fromDbValue(it) },
                notePathPrefix = overrides.optString(
                    "notePathPrefix", current.notePathPrefix
                ).ifBlank { DEFAULT_FNS_NOTE_PATH_PREFIX },
                fnsClientDeviceName = overrides.optString(
                    "fnsClientDeviceName", current.fnsClientDeviceName
                ),
                fnsAutoSyncOnHomeOpen = overrides.optBoolean(
                    "fnsAutoSyncOnHomeOpen", current.fnsAutoSyncOnHomeOpen
                ),
                fnsAutoSyncOnEditorOpen = overrides.optBoolean(
                    "fnsAutoSyncOnEditorOpen", current.fnsAutoSyncOnEditorOpen
                ),
                fnsPeriodicSyncIntervalSeconds = overrides.optInt(
                    "fnsPeriodicSyncIntervalSeconds", current.fnsPeriodicSyncIntervalSeconds
                ).coerceIn(MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS, MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS),
                multiFileFormat = overrides.optString(
                    "multiFileFormat", current.multiFileFormat
                ).ifBlank { DEFAULT_MULTI_FILE_FORMAT },
                enableTagsInFrontmatter = overrides.optBoolean(
                    "enableTagsInFrontmatter", current.enableTagsInFrontmatter
                ),
                useFixedTag = overrides.optBoolean(
                    "useFixedTag", current.useFixedTag
                ),
                fixedTag = overrides.optString(
                    "fixedTag", current.fixedTag
                ),
            )
            dao.upsert(updated.toEntity())
        }
    }

    suspend fun setVolumeTriggerEnabled(enabled: Boolean) {
        updateSettings { current ->
            current.copy(isVolumeTriggerEnabled = enabled)
        }
    }

    suspend fun setLongPressThresholdMs(thresholdMs: Long) {
        val normalized = thresholdMs.coerceIn(MIN_LONG_PRESS_THRESHOLD_MS, MAX_LONG_PRESS_THRESHOLD_MS)
        updateSettings { current ->
            current.copy(longPressThresholdMs = normalized)
        }
    }

    suspend fun setVolumeTriggerKey(triggerKey: VolumeTriggerKey) {
        updateSettings { current ->
            current.copy(volumeTriggerKey = triggerKey)
        }
    }

    suspend fun setVolumeHoldAutorecordArmMs(armMs: Long) {
        val normalized = armMs.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS)
        updateSettings { current ->
            current.copy(volumeHoldAutorecordArmMs = normalized)
        }
    }

    suspend fun setAutoCleanupImages(enabled: Boolean) {
        updateSettings { current ->
            current.copy(autoCleanupImages = enabled)
        }
    }

    suspend fun setShowSmartSidebarHandle(enabled: Boolean) {
        updateSettings { current ->
            current.copy(showSmartSidebarHandle = enabled)
        }
    }

    suspend fun setEnableFnsSync(enabled: Boolean) {
        updateSettings { current ->
            current.copy(enableFnsSync = enabled)
        }
    }

    suspend fun setFnsServerUrl(url: String) {
        updateSettings { current ->
            current.copy(fnsServerUrl = url)
        }
    }

    suspend fun setFnsVault(vault: String) {
        updateSettings { current ->
            current.copy(fnsVault = vault)
        }
    }

    suspend fun setFnsToken(token: String) {
        updateSettings { current ->
            current.copy(fnsToken = token)
        }
    }

    suspend fun setFnsSyncMode(mode: FnsSyncMode) {
        updateSettings { current ->
            current.copy(syncMode = mode)
        }
    }

    suspend fun setNotePathPrefix(prefix: String) {
        updateSettings { current ->
            current.copy(notePathPrefix = prefix.ifBlank { DEFAULT_FNS_NOTE_PATH_PREFIX })
        }
    }

    suspend fun setFnsClientDeviceName(name: String) {
        updateSettings { current ->
            current.copy(fnsClientDeviceName = name)
        }
    }

    suspend fun setFnsAutoSyncOnHomeOpen(enabled: Boolean) {
        updateSettings { current ->
            current.copy(fnsAutoSyncOnHomeOpen = enabled)
        }
    }

    suspend fun setFnsAutoSyncOnEditorOpen(enabled: Boolean) {
        updateSettings { current ->
            current.copy(fnsAutoSyncOnEditorOpen = enabled)
        }
    }

    suspend fun setFnsPeriodicSyncIntervalSeconds(seconds: Int) {
        val normalized =
            seconds.coerceIn(MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS, MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS)
        updateSettings { current ->
            current.copy(fnsPeriodicSyncIntervalSeconds = normalized)
        }
    }

    suspend fun setMultiFileFormat(format: String) {
        updateSettings { current ->
            current.copy(multiFileFormat = format.ifBlank { DEFAULT_MULTI_FILE_FORMAT })
        }
    }

    suspend fun setEnableTagsInFrontmatter(enabled: Boolean) {
        updateSettings { current ->
            current.copy(enableTagsInFrontmatter = enabled)
        }
    }

    suspend fun setUseFixedTag(enabled: Boolean) {
        updateSettings { current ->
            current.copy(useFixedTag = enabled)
        }
    }

    suspend fun setFixedTag(tag: String) {
        updateSettings { current ->
            current.copy(fixedTag = tag)
        }
    }

    private suspend fun updateSettings(transform: (TriggerSettings) -> TriggerSettings) {
        withContext(Dispatchers.IO) {
            val current = dao.getById(SINGLETON_SETTINGS_ID)?.toDomain() ?: TriggerSettings()
            val updated = transform(current)
            dao.upsert(updated.toEntity())
        }
    }
}

private fun TriggerSettingsEntity.toDomain(): TriggerSettings = TriggerSettings(
    isVolumeTriggerEnabled = isVolumeTriggerEnabled,
    longPressThresholdMs = longPressThresholdMs.coerceIn(
        MIN_LONG_PRESS_THRESHOLD_MS,
        MAX_LONG_PRESS_THRESHOLD_MS,
    ),
    volumeTriggerKey = VolumeTriggerKey.fromDbValue(volumeTriggerKey),
    volumeHoldAutorecordArmMs = volumeHoldAutorecordArmMs.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
    autoCleanupImages = autoCleanupImages,
    showSmartSidebarHandle = showSmartSidebarHandle,
    enableFnsSync = enableFnsSync,
    fnsServerUrl = fnsServerUrl,
    fnsVault = fnsVault,
    fnsToken = fnsToken,
    syncMode = FnsSyncMode.fromDbValue(syncMode),
    notePathPrefix = notePathPrefix.ifBlank { DEFAULT_FNS_NOTE_PATH_PREFIX },
    fnsClientDeviceName = fnsClientDeviceName,
    fnsAutoSyncOnHomeOpen = fnsAutoSyncOnHomeOpen,
    fnsAutoSyncOnEditorOpen = fnsAutoSyncOnEditorOpen,
    fnsPeriodicSyncIntervalSeconds = fnsPeriodicSyncIntervalSeconds.coerceIn(
        MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS,
        MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS,
    ),
    multiFileFormat = multiFileFormat.ifBlank { DEFAULT_MULTI_FILE_FORMAT },
    enableTagsInFrontmatter = enableTagsInFrontmatter,
    useFixedTag = useFixedTag,
    fixedTag = fixedTag,
)

private fun TriggerSettings.toEntity(): TriggerSettingsEntity = TriggerSettingsEntity(
    id = SINGLETON_SETTINGS_ID,
    isVolumeTriggerEnabled = isVolumeTriggerEnabled,
    longPressThresholdMs = longPressThresholdMs.coerceIn(
        MIN_LONG_PRESS_THRESHOLD_MS,
        MAX_LONG_PRESS_THRESHOLD_MS,
    ),
    volumeTriggerKey = volumeTriggerKey.dbValue,
    volumeHoldAutorecordArmMs = volumeHoldAutorecordArmMs.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
    autoCleanupImages = autoCleanupImages,
    showSmartSidebarHandle = showSmartSidebarHandle,
    enableFnsSync = enableFnsSync,
    fnsServerUrl = fnsServerUrl,
    fnsVault = fnsVault,
    fnsToken = fnsToken,
    syncMode = syncMode.dbValue,
    notePathPrefix = notePathPrefix.ifBlank { DEFAULT_FNS_NOTE_PATH_PREFIX },
    fnsClientDeviceName = fnsClientDeviceName,
    fnsAutoSyncOnHomeOpen = fnsAutoSyncOnHomeOpen,
    fnsAutoSyncOnEditorOpen = fnsAutoSyncOnEditorOpen,
    fnsPeriodicSyncIntervalSeconds = fnsPeriodicSyncIntervalSeconds.coerceIn(
        MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS,
        MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS,
    ),
    multiFileFormat = multiFileFormat.ifBlank { DEFAULT_MULTI_FILE_FORMAT },
    enableTagsInFrontmatter = enableTagsInFrontmatter,
    useFixedTag = useFixedTag,
    fixedTag = fixedTag,
)
