package com.minddump.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_remote_deletions")
data class PendingRemoteDeletionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Vault-relative path, e.g. `attachments/uuid.jpg`. */
    val remotePath: String,
    val createdAt: Long,
)
