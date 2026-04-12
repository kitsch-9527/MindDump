package com.example.minddump.feature.capsule.data

import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.FlashCapsuleDao
import com.example.minddump.feature.capsule.data.local.FlashCapsuleEntity
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.data.local.SyncStatusValues
import com.example.minddump.feature.capsule.data.local.TodoItemDao
import com.example.minddump.feature.capsule.data.local.TodoItemEntity
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem
import com.example.minddump.feature.capsule.domain.TodoProgress
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** One persisted todo line when inserting or replacing capsule todo items. */
data class TodoLineDraft(
    val text: String,
    val isDone: Boolean,
)

class CapsuleRepository(
    private val capsuleDao: FlashCapsuleDao,
    private val todoItemDao: TodoItemDao,
) {
    fun observeActiveDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveDesc().map { list -> list.map { it.toDomain() } }

    /** Todo lines grouped by capsule id for active TODO-mode capsules (overlay feed). */
    fun observeActiveTodoItemsByCapsule(): Flow<Map<Long, List<TodoItem>>> =
        todoItemDao.observeTodoItemsForActiveTodoCapsules().map { entities ->
            entities.groupBy { it.capsuleId }.mapValues { (_, rows) ->
                rows.map { it.toDomain() }
            }
        }

    suspend fun getById(id: Long): FlashCapsule? = withContext(Dispatchers.IO) {
        capsuleDao.getById(id)?.toDomain()
    }

    suspend fun insertNew(
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
            ?: return@withContext Result.failure(EmptyCapsuleContentException())
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        try {
            val now = System.currentTimeMillis()
            val entity = FlashCapsuleEntity(
                id = 0,
                content = content,
                capsuleType = capsuleType,
                inputMethod = inputMethod,
                source = source,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            )
            Result.success(capsuleDao.insert(entity))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun insertTodoCapsule(
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long> =
        insertTodoCapsule(
            lines = parseTodoLines(rawContent).map { TodoLineDraft(text = it, isDone = false) },
            capsuleType = capsuleType,
            inputMethod = inputMethod,
            source = source,
        )

    suspend fun insertTodoCapsule(
        lines: List<TodoLineDraft>,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val todoLines = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        if (todoLines.isEmpty()) {
            return@withContext Result.failure(EmptyTodoItemsException())
        }
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        try {
            val now = System.currentTimeMillis()
            val capsuleId = capsuleDao.insert(
                FlashCapsuleEntity(
                    id = 0,
                    content = todoLines.joinToString("\n") { it.text },
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    source = source,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    noteId = null,
                    syncStatus = SyncStatusValues.LOCAL_ONLY,
                    contentMode = ContentModeValues.TODO,
                ),
            )
            todoItemDao.insertAll(
                todoLines.mapIndexed { index, line ->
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
            Result.success(capsuleId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun softDeleteById(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = capsuleDao.softDelete(id = id, deletedAt = now, updatedAt = now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    /**
     * Insert or update a draft row (overlay debounce / idle save). Empty [rawContent] returns
     * [Result.success] with the current id and performs no write.
     */
    suspend fun upsertDraft(
        id: Long?,
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long?> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
        if (content == null) {
            return@withContext Result.success(id)
        }
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        try {
            if (id == null) {
                val now = System.currentTimeMillis()
                val entity = FlashCapsuleEntity(
                    id = 0,
                    content = content,
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    source = source,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    noteId = null,
                    syncStatus = SyncStatusValues.LOCAL_ONLY,
                    contentMode = ContentModeValues.NOTE,
                )
                Result.success(capsuleDao.insert(entity))
            } else {
                val existing = capsuleDao.getById(id)
                    ?: return@withContext Result.failure(CapsuleNotFoundException(id))
                val now = System.currentTimeMillis()
                val updated = existing.copy(
                    content = content,
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    updatedAt = now,
                    contentMode = existing.contentMode,
                )
                val rows = capsuleDao.update(updated)
                if (rows == 0) Result.failure(CapsuleNotFoundException(id))
                else Result.success(id)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateExisting(
        id: Long,
        rawContent: String,
        capsuleType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
            ?: return@withContext Result.failure(EmptyCapsuleContentException())
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        try {
            val existing = capsuleDao.getById(id)
                ?: return@withContext Result.failure(CapsuleNotFoundException(id))
            val now = System.currentTimeMillis()
            val updated = existing.copy(
                content = content,
                capsuleType = capsuleType,
                updatedAt = now,
                contentMode = existing.contentMode,
            )
            val rows = capsuleDao.update(updated)
            if (rows == 0) Result.failure(CapsuleNotFoundException(id))
            else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteHardById(id: Long) = withContext(Dispatchers.IO) {
        capsuleDao.getById(id)?.voiceRecordingPath?.let { path ->
            runCatching { File(path).delete() }
        }
        capsuleDao.deleteById(id)
    }

    suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (capsuleDao.getById(id) == null) {
                return@withContext Result.failure(CapsuleNotFoundException(id))
            }
            val now = System.currentTimeMillis()
            val rows = capsuleDao.updateVoiceRecordingPath(id, path, now)
            if (rows == 0) Result.failure(CapsuleNotFoundException(id))
            else Result.success(Unit)
        }

    fun observeDeletedDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeDeletedDesc().map { list -> list.map { it.toDomain() } }

    suspend fun restoreById(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = capsuleDao.restore(id, now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    /** Permanently removes soft-deleted capsules whose [FlashCapsuleEntity.deletedAt] is older than cutoff. */
    suspend fun purgeSoftDeletedOlderThan(retentionMillis: Long): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionMillis
        capsuleDao.purgeSoftDeletedBefore(cutoff)
    }

    fun observeTodoItems(capsuleId: Long): Flow<List<TodoItem>> =
        todoItemDao.observeByCapsuleId(capsuleId).map { rows -> rows.map { it.toDomain() } }

    suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem> = withContext(Dispatchers.IO) {
        todoItemDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
    }

    suspend fun replaceTodoItems(
        capsuleId: Long,
        lines: List<TodoLineDraft>,
        capsuleType: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            val normalized = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
            if (normalized.isEmpty()) {
                return@withContext Result.failure(EmptyTodoItemsException())
            }
            if (!isKnownCapsuleType(capsuleType)) {
                return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
            }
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
            val rows = capsuleDao.update(
                existing.copy(
                    content = normalized.joinToString("\n") { it.text },
                    capsuleType = capsuleType,
                    updatedAt = now,
                    contentMode = ContentModeValues.TODO,
                ),
            )
            if (rows == 0) Result.failure(CapsuleNotFoundException(capsuleId)) else Result.success(Unit)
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

    fun observeTodoProgress(capsuleId: Long): Flow<TodoProgress> =
        todoItemDao.observeByCapsuleId(capsuleId).map { rows ->
            val completed = rows.count { it.isDone }
            TodoProgress(totalCount = rows.size, completedCount = completed)
        }

    fun observeTodoProgressAll(): Flow<Map<Long, TodoProgress>> =
        todoItemDao.observeTodoProgressAll().map { rows ->
            rows.associate { row ->
                row.capsuleId to TodoProgress(
                    totalCount = row.totalCount,
                    completedCount = row.completedCount,
                )
            }
        }

    /**
     * Converts a todo capsule to a plain note: merges todo lines into [FlashCapsuleEntity.content]
     * as plain text (no `[ ]` / `[x]` markers), sets [FlashCapsuleEntity.contentMode] to
     * [ContentModeValues.NOTE], deletes todo rows, and persists [newCapsuleType] (the color the user
     * picked when leaving 待办). Passing
     * [CapsuleTypeValues.ORANGE] is coerced to [CapsuleTypeValues.BLUE] so a note never stays on the
     * todo-only color while in note mode.
     */
    suspend fun convertTodoCapsuleToNote(
        capsuleId: Long,
        newCapsuleType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        if (!isKnownCapsuleType(newCapsuleType) || newCapsuleType == CapsuleTypeValues.ALL) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$newCapsuleType"))
        }
        val persistedCapsuleType =
            if (newCapsuleType == CapsuleTypeValues.ORANGE) CapsuleTypeValues.BLUE else newCapsuleType
        val todoItems = todoItemDao.listByCapsuleIdSync(capsuleId)
        val merged = todoItems.joinToString("\n") { it.content }.ifBlank { existing.content }
        val now = System.currentTimeMillis()
        val rows = capsuleDao.update(
            existing.copy(
                content = merged,
                capsuleType = persistedCapsuleType,
                contentMode = ContentModeValues.NOTE,
                updatedAt = now,
            ),
        )
        if (rows == 0) {
            return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        }
        todoItemDao.deleteByCapsuleId(capsuleId)
        Result.success(Unit)
    }
}

private fun FlashCapsuleEntity.toDomain(): FlashCapsule = FlashCapsule(
    id = id,
    content = content,
    capsuleType = capsuleType,
    inputMethod = inputMethod,
    source = source,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    noteId = noteId,
    syncStatus = syncStatus,
    contentMode = contentMode,
    voiceRecordingPath = voiceRecordingPath,
)

private fun TodoItemEntity.toDomain(): TodoItem = TodoItem(
    id = id,
    capsuleId = capsuleId,
    content = content,
    sortOrder = sortOrder,
    isDone = isDone,
    doneAt = doneAt,
)

private fun trimmedNonBlankContent(raw: String): String? {
    val t = raw.trim()
    return t.takeIf { it.isNotEmpty() }
}

private fun parseTodoLines(raw: String): List<String> =
    raw.split("\n")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

private fun isKnownCapsuleType(value: String): Boolean =
    value == CapsuleTypeValues.RED ||
        value == CapsuleTypeValues.ORANGE ||
        value == CapsuleTypeValues.YELLOW ||
        value == CapsuleTypeValues.GREEN ||
        value == CapsuleTypeValues.BLUE

private fun isKnownInputMethod(value: String): Boolean =
    value == InputMethodValues.VOICE ||
        value == InputMethodValues.MANUAL ||
        value == InputMethodValues.MIXED

class EmptyCapsuleContentException : Exception("empty_capsule_content")
class EmptyTodoItemsException : Exception("empty_todo_items")

class CapsuleNotFoundException(val capsuleId: Long) : Exception("capsule_not_found:$capsuleId")
