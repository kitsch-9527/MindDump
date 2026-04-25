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
    /** 0 = do not auto-start hold-to-record after volume long-press overlay opens. */
    val volumeHoldAutorecordArmMs: Long = 0L,
    /** true = remove local image files when no capsule references remain. */
    val autoCleanupImages: Boolean = true,
)

const val SINGLETON_SETTINGS_ID = 1
