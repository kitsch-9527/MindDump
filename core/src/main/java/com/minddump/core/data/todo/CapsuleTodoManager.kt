package com.minddump.core.data.todo

import com.minddump.core.data.CapsuleNotFoundException
import com.minddump.core.data.EmptyTodoItemsException
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.data.isKnownCapsuleType
import com.minddump.core.data.lineTextContainsDisallowedNoteMediaRef
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.toDomain
import com.minddump.core.domain.TodoItem
import com.minddump.core.domain.TodoProgress
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class CapsuleTodoManager @Inject constructor(
    private val todoItemDao: TodoItemDao,
    private val capsuleDao: FlashCapsuleDao,
) {

    fun observeTodoItems(capsuleId: String): Flow<List<TodoItem>> =
        todoItemDao.observeByCapsuleId(capsuleId).map { rows -> rows.map { it.toDomain() } }

    suspend fun listTodoItemsSync(capsuleId: String): List<TodoItem> = withContext(Dispatchers.IO) {
        todoItemDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
    }

    suspend fun replaceTodoItems(
        capsuleId: String,
        lines: List<TodoLineDraft>,
        capsuleType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val normalized = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        if (normalized.isEmpty()) {
            return@withContext Result.failure(EmptyTodoItemsException())
        }
        if (normalized.any { lineTextContainsDisallowedNoteMediaRef(it.text) }) {
            return@withContext Result.failure(IllegalStateException("todo_mode_media_not_supported"))
        }
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        try {
            val existing = capsuleDao.getById(capsuleId)
                ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
            val now = System.currentTimeMillis()
            todoItemDao.deleteByCapsuleId(capsuleId)
            todoItemDao.insertAll(
                normalized.mapIndexed { index, line ->
                    TodoItemEntity(
                        capsuleId = capsuleId,
                        content = line.text,
                        sortOrder = index,
                        isDone = line.isDone,
                        doneAt = if (line.isDone) now else null,
                        createdAt = now,
                        updatedAt = now,
                    )
                },
            )
            capsuleDao.update(
                existing.copy(
                    content = normalized.joinToString("\n") { it.text },
                    capsuleType = capsuleType,
                    updatedAt = now,
                    contentMode = ContentModeValues.TODO,
                    syncStatus = SyncStatusValues.LOCAL_ONLY,
                ),
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleTodoItemDone(itemId: Long, isDone: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val rows = todoItemDao.updateDone(
                id = itemId,
                isDone = isDone,
                doneAt = if (isDone) now else null,
                updatedAt = now,
            )
            if (rows == 0) Result.failure(IllegalStateException("todo_item_not_found:$itemId"))
            else Result.success(Unit)
        }

    fun observeTodoProgress(capsuleId: String): Flow<TodoProgress> =
        todoItemDao.observeByCapsuleId(capsuleId).map { rows ->
            val completed = rows.count { it.isDone }
            TodoProgress(totalCount = rows.size, completedCount = completed)
        }

    fun observeTodoProgressAll(): Flow<Map<String, TodoProgress>> =
        todoItemDao.observeTodoProgressAll().map { rows ->
            rows.associate { row ->
                row.capsuleId to TodoProgress(
                    totalCount = row.totalCount,
                    completedCount = row.completedCount,
                )
            }
        }

    suspend fun convertTodoCapsuleToNote(
        capsuleId: String,
        newCapsuleType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        if (!isKnownCapsuleType(newCapsuleType) || newCapsuleType == CapsuleType.ALL) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$newCapsuleType"))
        }
        val todoItems = todoItemDao.listByCapsuleIdSync(capsuleId)
        val merged = todoItems.joinToString("\n") { it.content }.ifBlank { existing.content }
        val now = System.currentTimeMillis()
        val rows = capsuleDao.update(
            existing.copy(
                content = merged,
                capsuleType = newCapsuleType,
                contentMode = ContentModeValues.NOTE,
                updatedAt = now,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
            ),
        )
        if (rows == 0) return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        todoItemDao.deleteByCapsuleId(capsuleId)
        Result.success(Unit)
    }
}
