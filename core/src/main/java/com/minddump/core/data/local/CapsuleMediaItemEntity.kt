package com.minddump.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * DB v24 基线（19 号 T3）：删除 `remotePath`（同步遗留），新增 `extensions` 前向兼容 JSON。
 * `uri` 仍为本地 URI；未来同步重新引入远端列时走迁移。
 */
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
    /** 前向兼容 JSON 对象（默认 NULL；schema 冻结期承接新字段）。 */
    val extensions: String? = null,
)

data class CapsuleFirstMediaRow(
    val capsuleId: String,
    val uri: String,
)

data class CapsuleActiveMediaRow(
    val capsuleId: String,
    val mediaId: Long,
    val uri: String,
    val mimeType: String,
)
