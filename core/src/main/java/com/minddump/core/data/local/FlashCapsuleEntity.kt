package com.minddump.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "flash_capsules",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["deletedAt"]),
    ],
)
data class FlashCapsuleEntity(
    @PrimaryKey val id: String,
    val content: String,
    /** One of [CapsuleType] name values. */
    val capsuleType: String,
    /** One of [InputMethodValues]. */
    val inputMethod: String,
    /** Entry / trigger trace; DB column remains `source`. */
    @ColumnInfo(name = "source") val triggerSource: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    /** App-level sync state string; persistence does not enforce transitions (no state machine yet). */
    val syncStatus: String,
    /** One of [ContentModeValues]. */
    val contentMode: String,
    /** Absolute path to a local WAV recording, if any. */
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    /** JSON array string; DB column `tags`. */
    @ColumnInfo(name = "tags") val tags: String? = null,
    /** Obsidian `Source:` line payload. */
    val attributionSource: String? = null,
)

object InputMethodValues {
    const val VOICE = "voice"
    const val MANUAL = "manual"
    const val MIXED = "mixed"
}

object SyncStatusValues {
    const val LOCAL_ONLY = "LOCAL_ONLY"
    const val SYNCED = "SYNCED"
    const val PENDING_PUSH = "PENDING_PUSH"
    const val PENDING_PULL = "PENDING_PULL"
    const val SYNC_FAILED = "SYNC_FAILED"
    const val CONFLICT = "CONFLICT"
}

object ContentModeValues {
    const val NOTE = "NOTE"
    const val TODO = "TODO"
}
