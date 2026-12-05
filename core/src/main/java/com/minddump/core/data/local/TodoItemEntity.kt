package com.minddump.core.data.local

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
    val capsuleId: String,
    val content: String,
    val sortOrder: Int,
    val isDone: Boolean,
    val doneAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

data class TodoProgressRow(
    val capsuleId: String,
    val totalCount: Int,
    val completedCount: Int,
)

/** 侧边栏待办 feed 行（23 号 §3.2）：列名与 [TodoItemDao.observeTodoFeedForSidebar] 的 SQL 别名一一对应。 */
data class TodoFeedRow(
    val id: Long,          // todoItem id
    val capsuleId: String,
    val content: String,
    val isDone: Boolean,   // 保留已完成行：撤销窗期间需要渲染划线态
    val sortOrder: Int,
    val capsuleType: String,   // BLUE/RED/YELLOW/GREEN/ORANGE（CapsuleTypeValues）
    val isPinned: Boolean = false, // 所属胶囊是否置顶（2026-11-28 用户定案：置顶胶囊的待办优先显示）
)

/**
 * 侧边栏最近胶囊 feed 行（24 号 §3.3，只读视图）：
 * 非删除且**没有未完成待办行**的胶囊（有待办行进待办区的胶囊不进最近区；
 * 其待办全部勾完的胶囊可回归最近区）。LIMIT 5 在 SQL 层截断。
 */
data class RecentFeedRow(
    val id: Long,              // flash_capsules rowid（DIFF 用）
    val capsuleId: String,
    val capsuleType: String,   // BLUE/RED/YELLOW/GREEN/ORANGE（CapsuleTypeValues）
    val content: String,
    val voiceRecordingPath: String?,
    val updatedAt: Long,
    val mediaCount: Int,       // 图片附件数（27 号 Q21 胶囊图片标）
)
