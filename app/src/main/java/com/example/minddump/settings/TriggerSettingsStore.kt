package com.example.minddump.settings

import android.content.Context
import com.example.minddump.di.RepositoryModule
import com.example.minddump.settings.data.local.TriggerSettingsDao
import com.example.minddump.settings.data.local.TriggerSettingsEntity
import com.example.minddump.settings.data.local.SINGLETON_SETTINGS_ID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class VolumeTriggerKey(
    val dbValue: String
) {
    VOLUME_DOWN("volume_down"),
    VOLUME_UP("volume_up");

    fun toKeyCode(): Int =
        when (this) {
            VOLUME_DOWN -> android.view.KeyEvent.KEYCODE_VOLUME_DOWN
            VOLUME_UP -> android.view.KeyEvent.KEYCODE_VOLUME_UP
        }

    companion object {
        fun fromDbValue(value: String?): VolumeTriggerKey {
            return entries.firstOrNull { it.dbValue == value } ?: VOLUME_DOWN
        }
    }
}

const val DEFAULT_LONG_PRESS_THRESHOLD_MS = 650L
const val MIN_LONG_PRESS_THRESHOLD_MS = 50L
const val MAX_LONG_PRESS_THRESHOLD_MS = 2_000L

/** Fixed idle auto-save delay for volume-key overlay quick capture. */
const val DEFAULT_VOLUME_IDLE_AUTOSAVE_MS = 180_000L

const val DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS = 0L
const val MAX_VOLUME_HOLD_AUTORECORD_ARM_MS = 3_000L

data class TriggerSettings(
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS,
    val volumeTriggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN,
    /**
     * After the volume long-press overlay opens, wait this many milliseconds before starting
     * hold-to-record. If the volume key is released before recording starts, only text editing is
     * used. 0 disables automatic recording (default).
     */
    val volumeHoldAutorecordArmMs: Long = DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS,
    /** If true, unreferenced local image files under app attachments are deleted automatically. */
    val autoCleanupImages: Boolean = true,
)

class TriggerSettingsStore(
    private val dao: TriggerSettingsDao
) {
    constructor(context: Context) : this(
        RepositoryModule.provideMindDumpDatabase(context.applicationContext).triggerSettingsDao()
    )

    val settingsFlow: Flow<TriggerSettings> = dao.observeById(SINGLETON_SETTINGS_ID).map { entity ->
        entity?.toDomain() ?: TriggerSettings()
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
        MAX_LONG_PRESS_THRESHOLD_MS
    ),
    volumeTriggerKey = VolumeTriggerKey.fromDbValue(volumeTriggerKey),
    volumeHoldAutorecordArmMs = volumeHoldAutorecordArmMs.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
    autoCleanupImages = autoCleanupImages,
)

private fun TriggerSettings.toEntity(): TriggerSettingsEntity = TriggerSettingsEntity(
    isVolumeTriggerEnabled = isVolumeTriggerEnabled,
    longPressThresholdMs = longPressThresholdMs.coerceIn(
        MIN_LONG_PRESS_THRESHOLD_MS,
        MAX_LONG_PRESS_THRESHOLD_MS
    ),
    volumeTriggerKey = volumeTriggerKey.dbValue,
    volumeHoldAutorecordArmMs = volumeHoldAutorecordArmMs.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS),
    autoCleanupImages = autoCleanupImages,
)
