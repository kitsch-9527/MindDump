package com.minddump.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "capsule_media_items",
    foreignKeys = [
        ForeignKey(
            entity = FlashCapsuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["capsuleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["capsuleId"]),
        Index(value = ["capsuleId", "sortOrder"]),
    ],
)
data class CapsuleMediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capsuleId: String,
    val uri: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val sizeBytes: Long?,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    /** Vault-relative path on the server for upload/download; null until synced. */
    val remotePath: String? = null,
)

data class CapsuleFirstMediaRow(
    val capsuleId: String,
    val uri: String,
    val remotePath: String?,
)

data class CapsuleActiveMediaRow(
    val capsuleId: String,
    val mediaId: Long,
    val uri: String,
    val mimeType: String,
    val remotePath: String?,
)
