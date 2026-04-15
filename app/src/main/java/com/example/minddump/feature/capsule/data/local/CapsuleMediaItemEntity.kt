package com.example.minddump.feature.capsule.data.local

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
    val capsuleId: Long,
    val uri: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val sizeBytes: Long?,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
)
