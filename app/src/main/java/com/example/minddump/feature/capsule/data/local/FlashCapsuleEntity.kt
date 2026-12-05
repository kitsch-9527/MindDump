package com.example.minddump.feature.capsule.data.local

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
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    /** One of [CapsuleTypeValues]. */
    val capsuleType: String,
    /** One of [InputMethodValues]. */
    val inputMethod: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val noteId: String?,
    /** Placeholder for later sync; Phase 1 uses [SyncStatusValues.LOCAL_ONLY] only. */
    val syncStatus: String,
    /** One of [ContentModeValues]. */
    val contentMode: String,
    /** Absolute path to a local WAV recording, if any. */
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
)

object CapsuleTypeValues {
    /** List filter: show all capsule types. */
    const val ALL = "ALL"

    const val RED = "RED"
    const val ORANGE = "ORANGE"
    const val YELLOW = "YELLOW"
    const val GREEN = "GREEN"
    const val BLUE = "BLUE"
}

object InputMethodValues {
    const val VOICE = "voice"
    const val MANUAL = "manual"
    const val MIXED = "mixed"
}

object SyncStatusValues {
    const val LOCAL_ONLY = "LOCAL_ONLY"
}

object ContentModeValues {
    const val NOTE = "NOTE"
    const val TODO = "TODO"
}
