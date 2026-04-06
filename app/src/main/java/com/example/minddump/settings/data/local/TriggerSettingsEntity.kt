package com.example.minddump.settings.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trigger_settings")
data class TriggerSettingsEntity(
    @PrimaryKey
    val id: Int = SINGLETON_SETTINGS_ID,
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = 650L,
    val volumeTriggerKey: String = "volume_down",
    val volumeIdleAutosaveMs: Long = 180_000L
)

const val SINGLETON_SETTINGS_ID = 1
