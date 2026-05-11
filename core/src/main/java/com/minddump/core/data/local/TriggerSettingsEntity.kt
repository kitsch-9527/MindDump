package com.minddump.core.data.local

import androidx.room.ColumnInfo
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
    /** Smart sidebar edge handle over accessibility overlay (TYPE_ACCESSIBILITY_OVERLAY). */
    val showSmartSidebarHandle: Boolean = false,
    /** Fast Note Sync (FNS) / Obsidian vault sync — Phase 1: persistence + UI only. */
    val enableFnsSync: Boolean = false,
    val fnsServerUrl: String = "",
    val fnsVault: String = "",
    val fnsToken: String = "",
    /** Stored text matches `FnsSyncMode.dbValue` (REALTIME_WS / REST_ONLY / HYBRID). */
    val syncMode: String = "REALTIME_WS",
    val notePathPrefix: String = "MindDump/",
    /** Shown as FNS `ClientInfo.name` when non-blank; otherwise device model is used at send time. */
    val fnsClientDeviceName: String = "",
    /** When true, opening the capsule list runs a one-shot FNS sync (same as「立即同步」). */
    val fnsAutoSyncOnHomeOpen: Boolean = false,
    /** When true, opening the in-app editor (new capture or existing note) runs a one-shot FNS sync. */
    val fnsAutoSyncOnEditorOpen: Boolean = false,
    /**
     * Seconds between periodic FNS inbound pulls when the push queue is empty; 0 = off.
     * SQL column name kept for schema continuity (values are seconds since DB v18).
     */
    @ColumnInfo(name = "fnsPeriodicPullIntervalMinutes")
    val fnsPeriodicSyncIntervalSeconds: Int = 0,
    /** Filename format template for multi-file Jot day files. "{date}" is replaced with YYYYMMDD. */
    val multiFileFormat: String = "mindump-{date}.md",
    /** When true, write user tags into YAML frontmatter of day files. */
    val enableTagsInFrontmatter: Boolean = false,
    /** When true, append [fixedTag] to the tags frontmatter (ignored unless [enableTagsInFrontmatter]). */
    val useFixedTag: Boolean = false,
    /** Fixed tag string (without `#`) to add to every Jot day file frontmatter. */
    val fixedTag: String = "",
)

const val SINGLETON_SETTINGS_ID = 1
