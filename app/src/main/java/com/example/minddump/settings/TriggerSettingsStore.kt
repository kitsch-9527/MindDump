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

/** 0 = only debounced / onStop flush, no idle timer. */
const val DEFAULT_VOLUME_IDLE_AUTOSAVE_MS = 180_000L
const val MIN_VOLUME_IDLE_AUTOSAVE_MS = 0L
const val MAX_VOLUME_IDLE_AUTOSAVE_MS = 30 * 60 * 1000L

data class TriggerSettings(
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS,
    val volumeTriggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN,
    /** Idle auto-save after last edit for volume-key quick capture; 0 disables the timer. */
    val volumeIdleAutosaveMs: Long = DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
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

    suspend fun setVolumeIdleAutosaveMs(ms: Long) {
        val normalized = ms.coerceIn(MIN_VOLUME_IDLE_AUTOSAVE_MS, MAX_VOLUME_IDLE_AUTOSAVE_MS)
        updateSettings { current ->
            current.copy(volumeIdleAutosaveMs = normalized)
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
    volumeIdleAutosaveMs = volumeIdleAutosaveMs.coerceIn(
        MIN_VOLUME_IDLE_AUTOSAVE_MS,
        MAX_VOLUME_IDLE_AUTOSAVE_MS
    )
)

private fun TriggerSettings.toEntity(): TriggerSettingsEntity = TriggerSettingsEntity(
    isVolumeTriggerEnabled = isVolumeTriggerEnabled,
    longPressThresholdMs = longPressThresholdMs.coerceIn(
        MIN_LONG_PRESS_THRESHOLD_MS,
        MAX_LONG_PRESS_THRESHOLD_MS
    ),
    volumeTriggerKey = volumeTriggerKey.dbValue,
    volumeIdleAutosaveMs = volumeIdleAutosaveMs.coerceIn(
        MIN_VOLUME_IDLE_AUTOSAVE_MS,
        MAX_VOLUME_IDLE_AUTOSAVE_MS
    )
)
