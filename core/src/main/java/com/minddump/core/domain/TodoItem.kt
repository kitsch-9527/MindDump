package com.minddump.core.domain

data class TodoItem(
    val id: Long,
    val capsuleId: String,
    val content: String,
    val sortOrder: Int,
    val isDone: Boolean,
    val doneAt: Long?,
)

data class TodoProgress(
    val totalCount: Int,
    val completedCount: Int,
) {
    val allDone: Boolean = totalCount > 0 && completedCount == totalCount
}
