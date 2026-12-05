package com.example.minddump.feature.capsule.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "capsule_todo_items",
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
        Index(value = ["capsuleId", "isDone"]),
    ],
)
data class TodoItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capsuleId: Long,
    val content: String,
    val sortOrder: Int,
    val isDone: Boolean,
    val doneAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

data class TodoProgressRow(
    val capsuleId: Long,
    val totalCount: Int,
    val completedCount: Int,
)
