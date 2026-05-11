package com.minddump.core.settings

enum class VolumeTriggerKey(
    val dbValue: String,
) {
    VOLUME_DOWN("volume_down"),
    VOLUME_UP("volume_up");

    fun toKeyCode(): Int =
        when (this) {
            VOLUME_DOWN -> android.view.KeyEvent.KEYCODE_VOLUME_DOWN
            VOLUME_UP -> android.view.KeyEvent.KEYCODE_VOLUME_UP
        }

    companion object {
        fun fromDbValue(value: String?): VolumeTriggerKey =
            entries.firstOrNull { it.dbValue == value } ?: VOLUME_DOWN
    }
}

enum class FnsSyncMode(
    val dbValue: String,
) {
    REALTIME_WS("REALTIME_WS"),
    REST_ONLY("REST_ONLY"),
    HYBRID("HYBRID");

    companion object {
        fun fromDbValue(value: String?): FnsSyncMode =
            entries.firstOrNull { it.dbValue == value } ?: REALTIME_WS
    }
}

const val DEFAULT_LONG_PRESS_THRESHOLD_MS = 650L
const val MIN_LONG_PRESS_THRESHOLD_MS = 50L
const val MAX_LONG_PRESS_THRESHOLD_MS = 2_000L

const val DEFAULT_VOLUME_IDLE_AUTOSAVE_MS = 180_000L

const val DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS = 0L
const val MAX_VOLUME_HOLD_AUTORECORD_ARM_MS = 3_000L

const val DEFAULT_FNS_NOTE_PATH_PREFIX = "MindDump/"
const val DEFAULT_MULTI_FILE_FORMAT = "mindump-{date}.md"

const val MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS = 0
const val MAX_FNS_PERIODIC_PULL_INTERVAL_SECONDS = 24 * 60 * 60
const val MAX_FNS_PERIODIC_SYNC_INTERVAL_SECONDS = MAX_FNS_PERIODIC_PULL_INTERVAL_SECONDS

data class TriggerSettings(
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS,
    val volumeTriggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN,
    val volumeHoldAutorecordArmMs: Long = DEFAULT_VOLUME_HOLD_AUTORECORD_ARM_MS,
    val autoCleanupImages: Boolean = true,
    val showSmartSidebarHandle: Boolean = false,
    val enableFnsSync: Boolean = false,
    val fnsServerUrl: String = "",
    val fnsVault: String = "",
    val fnsToken: String = "",
    val syncMode: FnsSyncMode = FnsSyncMode.REALTIME_WS,
    val notePathPrefix: String = DEFAULT_FNS_NOTE_PATH_PREFIX,
    val fnsClientDeviceName: String = "",
    val fnsAutoSyncOnHomeOpen: Boolean = false,
    val fnsAutoSyncOnEditorOpen: Boolean = false,
    val fnsPeriodicSyncIntervalSeconds: Int = MIN_FNS_PERIODIC_PULL_INTERVAL_SECONDS,
    val multiFileFormat: String = DEFAULT_MULTI_FILE_FORMAT,
    val enableTagsInFrontmatter: Boolean = false,
    val useFixedTag: Boolean = false,
    val fixedTag: String = "",
)
