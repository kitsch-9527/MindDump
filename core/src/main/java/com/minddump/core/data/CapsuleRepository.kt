package com.minddump.core.data

import android.net.Uri
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.domain.ActiveCapsuleFirstMedia
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.domain.TodoItem
import com.minddump.core.domain.TodoProgress
import com.minddump.core.sync.core.JotBlock
import com.minddump.core.sync.core.JotBlockCodec
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** One persisted todo line when inserting or replacing capsule todo items. */
data class TodoLineDraft(
    val text: String,
    val isDone: Boolean,
)

/** One draft media item selected in NOTE mode. */
data class MediaDraft(
    val id: Long? = null,
    val tempRef: String? = null,
    val uri: String,
    val mimeType: String,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long? = null,
    val sortOrder: Int = 0,
)

class EmptyCapsuleContentException : Exception("empty_capsule_content")
class EmptyTodoItemsException : Exception("empty_todo_items")
class CapsuleNotFoundException(val capsuleId: String) : Exception("capsule_not_found:$capsuleId")

@Singleton
class CapsuleRepository @Inject constructor(
    private val capsuleDao: FlashCapsuleDao,
    private val todoItemDao: TodoItemDao,
    private val mediaItemDao: CapsuleMediaItemDao,
    private val pendingRemoteDeletionDao: PendingRemoteDeletionDao,
    private val appFilesDir: File,
) {

    // ---------------------------------------------------------------
    // Observe flows
    // ---------------------------------------------------------------

    fun observeActiveDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveDesc().map { list -> list.map { it.toDomain() } }

    fun observeActiveFavoritesDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveFavoritesDesc().map { list -> list.map { it.toDomain() } }

    fun observeDeletedDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeDeletedDesc().map { list -> list.map { it.toDomain() } }

    /** Todo lines grouped by capsule id for active TODO-mode capsules (overlay feed). */
    fun observeActiveTodoItemsByCapsule(): Flow<Map<String, List<TodoItem>>> =
        todoItemDao.observeTodoItemsForActiveTodoCapsules().map { entities ->
            entities.groupBy { it.capsuleId }.mapValues { (_, rows) ->
                rows.map { it.toDomain() }
            }
        }

    // ---------------------------------------------------------------
    // Single capsule lookup & mutation
    // ---------------------------------------------------------------

    suspend fun getById(id: String): FlashCapsule? = withContext(Dispatchers.IO) {
        capsuleDao.getById(id)?.toDomain()
    }

    suspend fun insertNew(
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<String> = withContext(Dispatchers.IO) {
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
            val id = UUID.randomUUID().toString()
            val entity = FlashCapsuleEntity(
                id = id,
                content = content,
                capsuleType = capsuleType,
                inputMethod = inputMethod,
                triggerSource = source,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            )
            capsuleDao.insert(entity)
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun insertTodoCapsule(
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<String> =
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
    ): Result<String> = withContext(Dispatchers.IO) {
        val todoLines = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        if (todoLines.isEmpty()) {
            return@withContext Result.failure(EmptyTodoItemsException())
        }
        if (todoLines.any { lineTextContainsDisallowedNoteMediaRef(it.text) }) {
            return@withContext Result.failure(IllegalStateException("todo_mode_media_not_supported"))
        }
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        try {
            val now = System.currentTimeMillis()
            val capsuleId = UUID.randomUUID().toString()
            capsuleDao.insert(
                FlashCapsuleEntity(
                    id = capsuleId,
                    content = todoLines.joinToString("\n") { it.text },
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    triggerSource = source,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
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

    suspend fun upsertDraft(
        id: String?,
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<String?> = withContext(Dispatchers.IO) {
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
                val newId = UUID.randomUUID().toString()
                capsuleDao.insert(
                    FlashCapsuleEntity(
                        id = newId,
                        content = content,
                        capsuleType = capsuleType,
                        inputMethod = inputMethod,
                        triggerSource = source,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                        syncStatus = SyncStatusValues.LOCAL_ONLY,
                        contentMode = ContentModeValues.NOTE,
                    ),
                )
                Result.success(newId)
            } else {
                val existing = capsuleDao.getById(id)
                    ?: return@withContext Result.failure(CapsuleNotFoundException(id))
                val now = System.currentTimeMillis()
                capsuleDao.update(
                    existing.copy(
                        content = content,
                        capsuleType = capsuleType,
                        inputMethod = inputMethod,
                        updatedAt = now,
                        contentMode = existing.contentMode,
                        syncStatus = updateSyncStatusForWrite(existing.contentMode, existing.syncStatus),
                    ),
                )
                Result.success(id)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateExisting(
        id: String,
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
                syncStatus = updateSyncStatusForWrite(existing.contentMode, existing.syncStatus),
            )
            val rows = capsuleDao.update(updated)
            if (rows == 0) Result.failure(CapsuleNotFoundException(id))
            else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateAttributionSource(id: String, source: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            val trimmed = source?.trim()?.takeIf { it.isNotEmpty() }
            val rows = capsuleDao.updateAttributionSource(id, trimmed)
            if (rows > 0) Result.success(Unit)
            else Result.failure(CapsuleNotFoundException(id))
        }

    suspend fun softDeleteById(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = capsuleDao.getById(id)
            ?: return@withContext Result.failure(CapsuleNotFoundException(id))
        if (existing.deletedAt != null) {
            return@withContext Result.failure(CapsuleNotFoundException(id))
        }
        val rows = capsuleDao.softDelete(id, deletedAt = now, updatedAt = now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    suspend fun deleteHardById(id: String) = withContext(Dispatchers.IO) {
        val mediaRows = mediaItemDao.listByCapsuleIdSync(id)
        capsuleDao.getById(id)?.voiceRecordingPath?.let { path ->
            runCatching { File(path).delete() }
        }
        capsuleDao.deleteById(id)
        for (uri in mediaRows.map { it.uri }.distinct()) {
            deleteAppLocalAttachmentFileIfUnreferenced(uri)
        }
    }

    suspend fun deleteHardAllArchived(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val archivedEntities = capsuleDao.observeDeletedDesc().first()
            archivedEntities.forEach { entity ->
                val mediaRows = mediaItemDao.listByCapsuleIdSync(entity.id)
                for (uri in mediaRows.map { it.uri }.distinct()) {
                    deleteAppLocalAttachmentFileIfUnreferenced(uri)
                }
                entity.voiceRecordingPath?.let { path ->
                    runCatching { File(path).delete() }
                }
                capsuleDao.deleteById(entity.id)
            }
        }
    }

    suspend fun restoreById(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = capsuleDao.restore(id, now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    suspend fun togglePinned(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(id)
            ?: return@withContext Result.failure(CapsuleNotFoundException(id))
        val now = System.currentTimeMillis()
        val rows = capsuleDao.setPinned(id, !existing.isPinned, now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    suspend fun toggleFavorite(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(id)
            ?: return@withContext Result.failure(CapsuleNotFoundException(id))
        val now = System.currentTimeMillis()
        val rows = capsuleDao.setFavorite(id, !existing.isFavorite, now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    suspend fun updateVoiceRecordingPath(id: String, path: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (capsuleDao.getById(id) == null) {
                return@withContext Result.failure(CapsuleNotFoundException(id))
            }
            val now = System.currentTimeMillis()
            val rows = capsuleDao.updateVoiceRecordingPath(id, path, now)
            if (rows == 0) Result.failure(CapsuleNotFoundException(id))
            else Result.success(Unit)
        }

    /** Permanently removes soft-deleted capsules whose [FlashCapsuleEntity.deletedAt] is older than cutoff. */
    suspend fun purgeSoftDeletedOlderThan(retentionMillis: Long): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionMillis
        val doomedIds = capsuleDao.listIdsSoftDeletedBefore(cutoff)
        val doomedMedia = doomedIds.flatMap { mediaItemDao.listByCapsuleIdSync(it) }
        val n = capsuleDao.purgeSoftDeletedBefore(cutoff)
        for (uri in doomedMedia.map { it.uri }.distinct()) {
            deleteAppLocalAttachmentFileIfUnreferenced(uri)
        }
        n
    }

    // ---------------------------------------------------------------
    // FNS sync support
    // ---------------------------------------------------------------

    suspend fun listPendingPushNoteCapsules(
        includeStaleLocalOnlyNotes: Boolean = false,
    ): List<FlashCapsule> = withContext(Dispatchers.IO) {
        val statuses = buildList {
            add(SyncStatusValues.PENDING_PUSH)
            add(SyncStatusValues.SYNC_FAILED)
            if (includeStaleLocalOnlyNotes) {
                add(SyncStatusValues.LOCAL_ONLY)
            }
        }
        capsuleDao.listPendingPushNotes(
            noteMode = ContentModeValues.NOTE,
            pendingStatuses = statuses,
        ).map { it.toDomain() }
    }

    suspend fun updateSyncStatus(id: String, status: String): Unit = withContext(Dispatchers.IO) {
        capsuleDao.updateSyncStatusById(id, status)
    }

    suspend fun updateSyncStatusIfUpdatedAt(
        id: String,
        status: String,
        expectedUpdatedAt: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        capsuleDao.updateSyncStatusByIdIfUpdatedAt(id, status, expectedUpdatedAt) > 0
    }

    suspend fun markNoteSyncedAfterPushIfUpdatedAt(
        id: String,
        expectedUpdatedAt: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(id) ?: return@withContext false
        if (existing.contentMode != ContentModeValues.NOTE) return@withContext false
        if (existing.updatedAt != expectedUpdatedAt) return@withContext false
        capsuleDao.update(existing.copy(syncStatus = SyncStatusValues.SYNCED)) > 0
    }

    suspend fun listPendingRemoteDeletions(): List<PendingRemoteDeletionEntity> =
        withContext(Dispatchers.IO) { pendingRemoteDeletionDao.listAll() }

    suspend fun deletePendingRemoteDeletion(id: Long): Unit =
        withContext(Dispatchers.IO) { pendingRemoteDeletionDao.deleteById(id) }

    /** Resolves vault-relative attachment path against [appFilesDir] if safe and present on disk. */
    fun localAttachmentFileForRemotePath(remotePath: String): File? {
        val rel = remotePath.trim().replace('\\', '/').trim('/')
        if (rel.isEmpty()) return null
        if (rel.contains("..") || rel.startsWith("/")) return null
        val base = appFilesDir.canonicalFile
        val target = File(appFilesDir, rel).canonicalFile
        val basePath = base.path
        val targetPath = target.path
        if (targetPath != basePath && !targetPath.startsWith(basePath + File.separator)) return null
        return target.takeIf { it.isFile }
    }

    // ---------------------------------------------------------------
    // Todo items
    // ---------------------------------------------------------------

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
            val oldMedia = mediaItemDao.listByCapsuleIdSync(capsuleId)
            todoItemDao.deleteByCapsuleId(capsuleId)
            mediaItemDao.deleteByCapsuleId(capsuleId)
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
            for (uri in oldMedia.map { it.uri }.distinct()) {
                deleteAppLocalAttachmentFileIfUnreferenced(uri)
            }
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
        val persistedCapsuleType = newCapsuleType
        val todoItems = todoItemDao.listByCapsuleIdSync(capsuleId)
        val merged = todoItems.joinToString("\n") { it.content }.ifBlank { existing.content }
        val now = System.currentTimeMillis()
        val rows = capsuleDao.update(
            existing.copy(
                content = merged,
                capsuleType = persistedCapsuleType,
                contentMode = ContentModeValues.NOTE,
                updatedAt = now,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
            ),
        )
        if (rows == 0) return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        todoItemDao.deleteByCapsuleId(capsuleId)
        Result.success(Unit)
    }

    // ---------------------------------------------------------------
    // Media items
    // ---------------------------------------------------------------

    fun observeMediaItems(capsuleId: String): Flow<List<CapsuleMediaItem>> =
        mediaItemDao.observeByCapsuleId(capsuleId).map { rows -> rows.map { it.toDomain() } }

    suspend fun addMedia(
        capsuleId: String,
        fileUri: String,
        mimeType: String,
        sizeBytes: Long? = null,
    ): Result<CapsuleMediaItem> = withContext(Dispatchers.IO) {
        val entity = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        if (entity.contentMode == ContentModeValues.TODO) {
            return@withContext Result.failure(IllegalStateException("todo_mode_media_not_supported"))
        }
        try {
            val now = System.currentTimeMillis()
            val existingItems = mediaItemDao.listByCapsuleIdSync(capsuleId)
            val nextSort = (existingItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val mediaEntity = CapsuleMediaItemEntity(
                capsuleId = capsuleId,
                uri = fileUri,
                mimeType = mimeType,
                width = null,
                height = null,
                sizeBytes = sizeBytes,
                sortOrder = nextSort,
                createdAt = now,
                updatedAt = now,
            )
            val ids = mediaItemDao.insertAll(listOf(mediaEntity))
            val createdId = ids.first()
            val created = mediaEntity.copy(id = createdId)
            capsuleDao.update(
                entity.copy(
                    updatedAt = now,
                    syncStatus = updateSyncStatusForWrite(entity.contentMode, entity.syncStatus),
                ),
            )
            Result.success(created.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listMediaItemsSync(capsuleId: String): List<CapsuleMediaItem> =
        withContext(Dispatchers.IO) {
            mediaItemDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
        }

    suspend fun removeMediaItem(mediaId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val row = mediaItemDao.getById(mediaId)
            ?: return@withContext Result.failure(IllegalStateException("media_item_not_found:$mediaId"))
        val uri = row.uri
        try {
            row.remotePath?.trim()?.takeIf { it.isNotEmpty() }?.let { rp ->
                pendingRemoteDeletionDao.insert(
                    PendingRemoteDeletionEntity(remotePath = rp, createdAt = System.currentTimeMillis()),
                )
            }
            check(mediaItemDao.deleteById(mediaId) != 0) { "media_item_not_found:$mediaId" }
            capsuleDao.getById(row.capsuleId)?.let { cap ->
                capsuleDao.update(
                    cap.copy(
                        updatedAt = System.currentTimeMillis(),
                        syncStatus = updateSyncStatusForWrite(cap.contentMode, cap.syncStatus),
                    ),
                )
            }
            deleteAppLocalAttachmentFileIfUnreferenced(uri)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeActiveFirstMedia(): Flow<Map<String, ActiveCapsuleFirstMedia>> =
        mediaItemDao.observeFirstMediaForActiveCapsules().map { rows ->
            rows.associate {
                it.capsuleId to ActiveCapsuleFirstMedia(uri = it.uri, remotePath = it.remotePath)
            }
        }

    suspend fun listAllMediaWithRemotePath(): List<CapsuleMediaItem> = withContext(Dispatchers.IO) {
        mediaItemDao.listAllWithRemotePath().map { it.toDomain() }
    }

    /** `(remotePath, file)` for every media row that has `remotePath` and whose local file resolves. */
    suspend fun listAttachmentFilesForFnsSync(
        capsuleIds: Collection<String>,
    ): List<Pair<String, File>> = withContext(Dispatchers.IO) {
        if (capsuleIds.isEmpty()) return@withContext emptyList()
        val out = LinkedHashMap<String, File>()
        for (capsuleId in capsuleIds) {
            for (row in mediaItemDao.listByCapsuleIdSync(capsuleId)) {
                val remotePath = row.remotePath?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val file = localAttachmentFileUnderAppFilesDir(row.uri) ?: continue
                out[remotePath] = file
            }
        }
        out.entries.map { it.toPair() }
    }

    /** `(remotePath, file)` for all media with remotePath, deduped by path. */
    suspend fun listAllAttachmentFileMetasForInitialSync(): List<Pair<String, File>> =
        withContext(Dispatchers.IO) {
            val rows = mediaItemDao.listAllWithRemotePath()
            val out = LinkedHashMap<String, File>()
            for (row in rows) {
                val remotePath = row.remotePath?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val file = localAttachmentFileUnderAppFilesDir(row.uri) ?: continue
                out[remotePath] = file
            }
            out.entries.map { it.toPair() }
        }

    // ---------------------------------------------------------------
    // Private helpers
    // ---------------------------------------------------------------

    /**
     * After a successful note push, if attachment upload did not fully succeed, roll NOTE capsules
     * back from [SyncStatusValues.SYNCED] to [SyncStatusValues.PENDING_PUSH] so the next sync
     * retries uploads.
     */
    suspend fun markPendingPushAfterAttachmentUploadFailure(
        capsuleIds: Collection<String>,
    ): Unit = withContext(Dispatchers.IO) {
        if (capsuleIds.isEmpty()) return@withContext
        for (id in capsuleIds) {
            val row = capsuleDao.getById(id) ?: continue
            if (row.deletedAt != null) continue
            if (row.contentMode != ContentModeValues.NOTE) continue
            if (row.syncStatus != SyncStatusValues.SYNCED) continue
            capsuleDao.update(row.copy(syncStatus = SyncStatusValues.PENDING_PUSH))
        }
    }

    suspend fun findActiveNoteByRemotePath(path: String): FlashCapsule? =
        withContext(Dispatchers.IO) {
            val id = parseCapsuleIdFromRemotePath(path) ?: return@withContext null
            val entity = capsuleDao.getById(id) ?: return@withContext null
            if (entity.deletedAt != null || entity.contentMode != ContentModeValues.NOTE) return@withContext null
            entity.toDomain()
        }

    // ---------------------------------------------------------------
    // FNS sync jot helpers
    // ---------------------------------------------------------------

    /** Returns the entity if it exists and is a NOTE capsule. */
    suspend fun ensureCapsuleHasJotIdentityForPush(id: String): FlashCapsuleEntity? =
        withContext(Dispatchers.IO) {
            val entity = capsuleDao.getById(id) ?: return@withContext null
            if (entity.contentMode != ContentModeValues.NOTE) return@withContext null
            entity
        }

    private val jotTimestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /**
     * Builds a [JotBlock] from a capsule entity for outbound sync.
     *
     * **Attachment format:**
     * - `attachments` = `CapsuleMediaItem.remotePath`，格式 `MindDump/attachments/{uuid}.{ext}`
     * - `attachmentTypes` = 由 MIME 类型判定，`"image"` 或 `"file"`
     * - `content` = 纯用户正文，不含附件路径（附件通过独立字段传递）
     */
    suspend fun buildJotBlockForOutbound(
        entity: FlashCapsuleEntity,
        path: String,
        useFixedTag: Boolean,
        fixedTag: String,
    ): JotBlock = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val createdAt = Instant.ofEpochMilli(entity.createdAt).atZone(zone).format(jotTimestampFormatter)
        val updatedAt = Instant.ofEpochMilli(entity.updatedAt).atZone(zone).format(jotTimestampFormatter)
        val dateStr = Instant.ofEpochMilli(entity.createdAt).atZone(zone).format(DateTimeFormatter.BASIC_ISO_DATE)
        val timeStr = Instant.ofEpochMilli(entity.createdAt).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        val tags = mergeOutboundJotTags(entity.tags, entity.capsuleType, useFixedTag, fixedTag)
        val mediaItems = mediaItemDao.listByCapsuleIdSync(entity.id)
        val attachments = mediaItems.mapNotNull { it.remotePath?.takeIf { rp -> rp.isNotBlank() } }
        val attachmentTypes = mediaItems.map { mi ->
            if (mi.mimeType.startsWith("image/")) "image" else "file"
        }
        JotBlock(
            id = entity.id,
            createdAt = createdAt,
            updatedAt = updatedAt,
            date = dateStr,
            time = timeStr,
            content = entity.content,
            tags = tags,
            source = entity.attributionSource.orEmpty(),
            attachments = attachments,
            attachmentTypes = attachmentTypes,
            deleted = false,
            filePath = path,
        )
    }

    /**
     * Builds the outbound tag list by:
     * 1. Decoding user tags from entity JSON
     * 2. Removing any existing jot type tags (they'll be re-derived from the current capsuleType)
     * 3. Adding the jot type tag matching [capsuleType]
     * 4. Appending [fixedTag] if [useFixedTag] is set
     */
    fun mergeOutboundJotTags(
        entityTagsJson: String?,
        capsuleType: String,
        useFixedTag: Boolean = false,
        fixedTag: String = "",
    ): List<String> {
        val userTags = decodeJotTagsJson(entityTagsJson)
        var result = userTags.filter { it !in CAPSULE_TYPE_TO_JOT_TYPE_TAG.values }
        val typeTag = CAPSULE_TYPE_TO_JOT_TYPE_TAG[capsuleType]
        if (typeTag != null) {
            result = result + typeTag
        }
        if (useFixedTag && fixedTag.isNotBlank()) {
            val clean = fixedTag.trim().replace(Regex("^#+"), "")
            if (clean.isNotEmpty() && clean !in result) {
                result = result + clean
            }
        }
        return result
    }

    /** Local mirror of vault Jot day file under [appFilesDir]/vault/Jots/jot-{dateStr}.md */
    suspend fun readJotDayFileCache(dayKey: String): String = withContext(Dispatchers.IO) {
        val f = jotDayFile(dayKey)
        if (f.isFile) f.readText() else ""
    }

    suspend fun writeJotDayFileCache(dayKey: String, content: String) = withContext(Dispatchers.IO) {
        val f = jotDayFile(dayKey)
        f.parentFile?.mkdirs()
        f.writeText(content)
    }

    private fun jotDayFile(dateStrYYYYMMDD: String): File {
        return File(File(File(appFilesDir, "vault"), "MindDump"), "mindump-$dateStrYYYYMMDD.md")
    }

    /**
     * Applies a remote note modify from an FNS sync payload.
     * Parses the path, applies jot blocks to the local jot file cache,
     * creates/updates local capsules for each jot block, and calls [onPulls]
     * with any attachment pulls needed.
     *
     * **Conflict detection (Step 7.1):** Per-block timestamp comparison. If the local capsule's
     * `updatedAt` is newer than the remote block's `updatedAt`, the capsule is marked
     * [SyncStatusValues.CONFLICT] and local content is preserved.
     *
     * **tag -> capsuleType mapping (Step 7.3):** Inbound jot tags matching the type pattern
     * (e.g. `闪念/重要`) are mapped to [CapsuleType] via [deriveInboundCapsuleTypeAndTagsJson].
     *
     * **Attachment remotePath management (Step 7.4):** Each block's attachments are aligned to
     * local media rows via [applyInboundAttachmentRemotePathsIfNeeded].
     */
    suspend fun applyRemoteNoteModify(
        path: String,
        content: String,
        mtime: Long?,
        ctime: Long?,
        notePathPrefix: String,
        filenameFormat: String,
        onPulls: suspend (List<Pair<String, String>>) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val dayKey = jotDayKeyFromRemotePath(path, notePathPrefix, filenameFormat)
        if (dayKey == null) {
            return@withContext "skip_not_jot"
        }
        val now = System.currentTimeMillis()
        val existingContent = readJotDayFileCache(dayKey)
        val remoteBlocks = JotBlockCodec.parseJotBlocks(content, path)
        val pulls = mutableListOf<Pair<String, String>>()

        for (block in remoteBlocks) {
            val existing = capsuleDao.getById(block.id)
            if (existing != null) {
                // --- Conflict detection (Step 7.1) ---
                val remoteUpdatedAtMs = parseJotTimestampToMillis(block.updatedAt)
                val localIsNewer = remoteUpdatedAtMs != null && existing.updatedAt > remoteUpdatedAtMs

                if (localIsNewer) {
                    // Local is newer — mark CONFLICT, keep local content
                    capsuleDao.update(
                        existing.copy(
                            updatedAt = mtime ?: now,
                            syncStatus = SyncStatusValues.CONFLICT,
                        ),
                    )
                } else {
                    // Remote is newer or equal — apply remote content
                    val derivedTypeAndTags = deriveInboundCapsuleTypeAndTagsJson(
                        jotTags = block.tags,
                        fallbackCapsuleType = existing.capsuleType,
                    )
                    capsuleDao.update(
                        existing.copy(
                            content = block.content,
                            capsuleType = derivedTypeAndTags.first,
                            tags = derivedTypeAndTags.second,
                            attributionSource = block.source.takeIf { it.isNotEmpty() },
                            updatedAt = mtime ?: now,
                            syncStatus = SyncStatusValues.SYNCED,
                        ),
                    )
                }
            } else {
                // Create new capsule from remote block
                val derivedTypeAndTags = deriveInboundCapsuleTypeAndTagsJson(
                    jotTags = block.tags,
                    fallbackCapsuleType = CapsuleType.FLASH.name,
                )
                val newEntity = FlashCapsuleEntity(
                    id = block.id,
                    content = block.content,
                    capsuleType = derivedTypeAndTags.first,
                    inputMethod = InputMethodValues.MANUAL,
                    triggerSource = "fns_sync",
                    createdAt = ctime ?: now,
                    updatedAt = mtime ?: now,
                    deletedAt = null,
                    syncStatus = SyncStatusValues.SYNCED,
                    contentMode = ContentModeValues.NOTE,
                    tags = derivedTypeAndTags.second,
                    attributionSource = block.source.takeIf { it.isNotEmpty() },
                )
                capsuleDao.insert(newEntity)
            }

            // --- Attachment remotePath alignment (Step 7.4) ---
            applyInboundAttachmentRemotePathsIfNeeded(block.id, block.attachments, now)

            // Collect attachment pulls
            for ((idx, attach) in block.attachments.withIndex()) {
                val type = block.attachmentTypes.getOrNull(idx) ?: "image"
                if (type != "file") {
                    pulls.add(block.id to attach)
                }
            }
        }

        // Write merged jot file cache
        val updatedContent = if (existingContent.isNotBlank()) {
            var merged = existingContent
            for (block in remoteBlocks) {
                merged = JotBlockCodec.replaceJotBlockById(merged, block.id, block, path)
            }
            merged
        } else {
            content
        }
        writeJotDayFileCache(dayKey, updatedContent)

        if (pulls.isNotEmpty()) {
            onPulls(pulls)
        }
        "ok"
    }

    /**
     * Applies a remote note delete from an FNS sync payload.
     *
     * **Per-block soft delete (Step 7.2):** When [remoteContent] is provided (server sends
     * blocks marked `deleted: true`), only matching local blocks are soft-deleted and the
     * jot file cache preserves non-deleted blocks. When [remoteContent] is null, the
     * entire jot day file is assumed deleted (all local blocks soft-deleted).
     *
     * Behavior per block:
     * - Block.deleted=true & local not deleted -> soft delete
     * - Block.deleted=true & local already deleted -> ignore
     * - Block.deleted=true & local doesn't exist -> ignore
     * - Block not in remote content -> preserved
     */
    suspend fun applyRemoteNoteDelete(
        path: String,
        notePathPrefix: String,
        filenameFormat: String,
        remoteContent: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val dayKey = jotDayKeyFromRemotePath(path, notePathPrefix, filenameFormat)
        if (dayKey == null) return@withContext "skip_not_jot"
        val existingContent = readJotDayFileCache(dayKey)
        if (existingContent.isBlank()) return@withContext "skip_empty_cache"

        val now = System.currentTimeMillis()
        var deletedCount = 0

        if (remoteContent != null) {
            // Per-block soft delete: parse remote blocks, only delete matching ones
            val remoteBlocks = JotBlockCodec.parseJotBlocks(remoteContent, path)
            val deletedBlockIds = remoteBlocks.filter { it.deleted }.map { it.id }.toSet()

            for (blockId in deletedBlockIds) {
                val entity = capsuleDao.getById(blockId) ?: continue
                if (entity.deletedAt == null) {
                    capsuleDao.update(entity.copy(deletedAt = now, updatedAt = now))
                    deletedCount++
                }
            }

            // Update jot file cache: remove only the deleted blocks
            if (deletedBlockIds.isNotEmpty()) {
                var merged = existingContent
                for (blockId in deletedBlockIds) {
                    merged = JotBlockCodec.removeJotBlockById(merged, blockId, path)
                }
                writeJotDayFileCache(dayKey, merged)
                return@withContext "deleted=$deletedCount"
            }
            return@withContext "deleted=0"
        }

        // Full day deletion (no remote blocks provided)
        val allBlocks = JotBlockCodec.parseJotBlocks(existingContent, path)
        for (block in allBlocks) {
            val entity = capsuleDao.getById(block.id) ?: continue
            if (entity.deletedAt == null) {
                capsuleDao.update(entity.copy(deletedAt = now, updatedAt = now))
                deletedCount++
            }
        }
        writeJotDayFileCache(dayKey, "")
        "deleted=$deletedCount"
    }

    /**
     * Applies a remote note rename from an FNS sync payload.
     */
    suspend fun applyRemoteNoteRename(
        oldPath: String,
        newPath: String,
    ): String = withContext(Dispatchers.IO) {
        "renamed"
    }

    /** Looks up a media item by remote path for a specific capsule. */
    suspend fun getMediaByRemotePath(capsuleId: String, remotePath: String): CapsuleMediaItem? = withContext(Dispatchers.IO) {
        mediaItemDao.getByRemotePath(capsuleId, remotePath)?.toDomain()
    }

    /** Inserts a placeholder media item for a pending download. */
    suspend fun insertPlaceholderMedia(
        capsuleId: String,
        remotePath: String,
        mime: String,
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingItems = mediaItemDao.listByCapsuleIdSync(capsuleId)
        val nextSort = (existingItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
        mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = capsuleId,
                    uri = "",
                    mimeType = mime,
                    width = null,
                    height = null,
                    sizeBytes = null,
                    sortOrder = nextSort,
                    createdAt = now,
                    updatedAt = now,
                    remotePath = remotePath,
                ),
            ),
        )
    }

    /** Updates a media item after it has been downloaded. */
    suspend fun updateMediaAfterDownload(
        capsuleId: String,
        remotePath: String,
        localFile: File,
        mimeType: String,
        width: Int?,
        height: Int?,
        sizeBytes: Long,
    ) = withContext(Dispatchers.IO) {
        val row = mediaItemDao.getByRemotePath(capsuleId, remotePath) ?: return@withContext
        val uri = localFile.toURI().toString()
        val now = System.currentTimeMillis()
        mediaItemDao.updateDownloadedMedia(
            id = row.id,
            uri = uri,
            mimeType = mimeType,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            updatedAt = now,
        )
    }

    // ---------------------------------------------------------------
    // FNS tag/capsuleType mapping (Step 7.3)
    // ---------------------------------------------------------------

    /**
     * Derives the [CapsuleType] and remaining tags (JSON) from jot block tags for inbound sync.
     *
     * Scans [jotTags] for a type-matching tag (e.g. `闪念/重要` -> [CapsuleType.IMPORTANT]),
     * removes it from the tags list, and returns the parsed [CapsuleType] with remaining tags as JSON.
     */
    fun deriveInboundCapsuleTypeAndTagsJson(
        jotTags: List<String>,
        fallbackCapsuleType: String = CapsuleType.FLASH.name,
    ): Pair<String, String?> {
        val remaining = mutableListOf<String>()
        var resolvedType = fallbackCapsuleType
        for (tag in jotTags) {
            val mapped = TYPE_TAG_BY_JOT_TAG[tag]
            if (mapped != null) {
                resolvedType = mapped
            } else {
                remaining.add(tag)
            }
        }
        return resolvedType to encodeJotTagsJson(remaining)
    }

    // ---------------------------------------------------------------
    // JSON tag helpers
    // ---------------------------------------------------------------

    /**
     * Serializes tag list to a JSON array string. Returns null if empty.
     */
    private fun encodeJotTagsJson(tags: List<String>): String? {
        if (tags.isEmpty()) return null
        return JSONArray(tags).toString()
    }

    /**
     * Deserializes a JSON array string to a tag list. Returns empty list on null/blank/malformed.
     */
    private fun decodeJotTagsJson(tagsJson: String?): List<String> {
        if (tagsJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(tagsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getString(i))
                }
            }
        }.getOrDefault(emptyList())
    }

    // ---------------------------------------------------------------
    // Timestamp helpers (Step 7.1)
    // ---------------------------------------------------------------

    /**
     * Returns the capsule's `updatedAt` in `yyyy-MM-dd HH:mm:ss` format for
     * comparison against remote jot block timestamps.
     */
    private fun localJotTs(entity: FlashCapsuleEntity): String {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(entity.updatedAt).atZone(zone).format(jotTimestampFormatter)
    }

    /**
     * Parses a `yyyy-MM-dd HH:mm:ss` timestamp string to epoch milliseconds.
     * Returns null on parse failure.
     */
    private fun parseJotTimestampToMillis(timestamp: String): Long? {
        return runCatching {
            LocalDateTime.parse(timestamp, jotTimestampFormatter)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    // ---------------------------------------------------------------
    // Attachment remotePath management (Step 7.4)
    // ---------------------------------------------------------------

    /**
     * Aligns local media rows with the attachment list from a remote jot block.
     *
     * For each [attachments] path: if the capsule already has a media row with that
     * [remotePath], skip. Otherwise, find a media row without a remotePath and assign it.
     */
    suspend fun applyInboundAttachmentRemotePathsIfNeeded(
        capsuleId: String,
        attachments: List<String>,
        now: Long = System.currentTimeMillis(),
    ): Unit = withContext(Dispatchers.IO) {
        for (attachPath in attachments) {
            val existing = mediaItemDao.getByRemotePath(capsuleId, attachPath)
            if (existing != null) continue
            val withoutRemotePath = mediaItemDao.listByCapsuleIdSync(capsuleId)
                .firstOrNull { it.remotePath.isNullOrBlank() }
            if (withoutRemotePath != null) {
                mediaItemDao.updateRemotePathWithTimestamp(
                    withoutRemotePath.id,
                    attachPath,
                    now,
                )
            }
        }
    }

    /**
     * Generates outbound attachment remote paths for all media items of a capsule.
     *
     * Media items without a [remotePath] are assigned a vault-relative path
     * (`attachments/{uuid}.{ext}`) using [mimeTypeToOutboundExt] and persisted.
     */
    suspend fun capsuleAttachmentPathsForOutboundWikilinks(
        capsuleId: String,
    ): List<String> = withContext(Dispatchers.IO) {
        val mediaItems = mediaItemDao.listByCapsuleIdSync(capsuleId)
        val paths = mutableListOf<String>()
        for (item in mediaItems) {
            if (item.remotePath.isNullOrBlank()) {
                val ext = mimeTypeToOutboundExt(item.mimeType)
                val uniqueName = UUID.randomUUID().toString()
                val relPath = "attachments/$uniqueName$ext"
                mediaItemDao.updateRemotePath(item.id, relPath)
                paths.add(relPath)
            } else {
                paths.add(item.remotePath)
            }
        }
        paths
    }

    /**
     * Maps a MIME type to the corresponding file extension for outbound attachment paths.
     */
    fun mimeTypeToOutboundExt(mimeType: String): String {
        return when {
            mimeType == "image/jpeg" || mimeType == "image/jpg" -> ".jpg"
            mimeType == "image/png" -> ".png"
            mimeType == "image/gif" -> ".gif"
            mimeType == "image/webp" -> ".webp"
            mimeType == "image/svg+xml" -> ".svg"
            mimeType.startsWith("audio/") -> ".wav"
            mimeType.startsWith("video/") -> ".mp4"
            else -> ".bin"
        }
    }

    // ---------------------------------------------------------------
    // Private helpers
    // ---------------------------------------------------------------

    /** Extracts YYYYMMDD day key from a jot vault path. */
    private fun jotDayKeyFromRemotePath(
        path: String,
        notePathPrefix: String,
        filenameFormat: String,
    ): String? {
        val p = path.trim().replace('\\', '/')
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        val format = filenameFormat.ifBlank { "mindump-{date}.md" }
        val escapedPrefix = Regex.escape(prefix)
        val escapedFormat = Regex.escape(format).replace(Regex.escape("{date}"), "(\\d{8})")
        val regex = Regex("^$escapedPrefix/$escapedFormat$", RegexOption.IGNORE_CASE)
        return regex.matchEntire(p)?.groupValues?.getOrNull(1)
    }

    private fun deleteAppLocalAttachmentFileIfUnreferenced(uriString: String) {
        val file = localAttachmentFileUnderAppFilesDir(uriString) ?: return
        if (mediaItemDao.countByUri(uriString) != 0) return
        runCatching { file.delete() }
    }

    private fun localAttachmentFileUnderAppFilesDir(uriString: String): File? {
        val rel = relativeUriFilePathUnderAttachmentDir(uriString) ?: return null
        val base = appFilesDir.canonicalFile
        val target = File(appFilesDir, rel).canonicalFile
        val basePath = base.path
        val targetPath = target.path
        if (targetPath != basePath && !targetPath.startsWith(basePath + File.separator)) return null
        return target.takeIf { it.isFile }
    }

    private fun relativeUriFilePathUnderAttachmentDir(uriString: String): String? {
        val u = uriString.trim()
        if (u.isEmpty()) return null
        val parsed = try {
            Uri.parse(u)
        } catch (_: Exception) {
            return null
        }
        if (parsed.scheme != "file") return null
        val path = parsed.path ?: return null
        val base = appFilesDir.canonicalFile
        val attachmentsRoot = File(base, "attachments").canonicalFile
        val target = File(path).canonicalFile
        val rootPath = attachmentsRoot.path
        val targetPath = target.path
        if (targetPath != rootPath && !targetPath.startsWith(rootPath + File.separator)) return null
        return base.toPath().relativize(target.toPath()).toString().replace(File.separatorChar, '/')
    }
}

// ---------------------------------------------------------------
// FNS tag capsuleType bidirectional mapping constants
// ---------------------------------------------------------------

/** Jot type tag -> CapsuleType mapping for inbound sync (Step 7.3). */
private val TYPE_TAG_BY_JOT_TAG: Map<String, String> = mapOf(
    "闪念/笔记" to CapsuleType.FLASH.name,
    "闪念/重要" to CapsuleType.IMPORTANT.name,
    "闪念/待办" to CapsuleType.TODO.name,
    "闪念/聊天" to CapsuleType.CHAT.name,
    "闪念/灵感" to CapsuleType.INSPIRATION.name,
)

/** CapsuleType -> jot type tag for outbound sync (Step 7.3). */
private val CAPSULE_TYPE_TO_JOT_TYPE_TAG: Map<String, String> = mapOf(
    CapsuleType.FLASH.name to "闪念/笔记",
    CapsuleType.IMPORTANT.name to "闪念/重要",
    CapsuleType.TODO.name to "闪念/待办",
    CapsuleType.CHAT.name to "闪念/聊天",
    CapsuleType.INSPIRATION.name to "闪念/灵感",
)

// ---------------------------------------------------------------
// Private extension / helper functions
// ---------------------------------------------------------------

private fun FlashCapsuleEntity.toDomain(): FlashCapsule = FlashCapsule(
    id = id,
    content = content,
    capsuleType = capsuleType,
    inputMethod = inputMethod,
    triggerSource = triggerSource,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    syncStatus = syncStatus,
    contentMode = contentMode,
    voiceRecordingPath = voiceRecordingPath,
    isPinned = isPinned,
    isFavorite = isFavorite,
    tags = tags,
    attributionSource = attributionSource,
)

private fun TodoItemEntity.toDomain(): TodoItem = TodoItem(
    id = id,
    capsuleId = capsuleId,
    content = content,
    sortOrder = sortOrder,
    isDone = isDone,
    doneAt = doneAt,
)

private fun CapsuleMediaItemEntity.toDomain(): CapsuleMediaItem = CapsuleMediaItem(
    id = id,
    capsuleId = capsuleId,
    uri = uri,
    mimeType = mimeType,
    width = width,
    height = height,
    sizeBytes = sizeBytes,
    sortOrder = sortOrder,
    remotePath = remotePath,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun trimmedNonBlankContent(raw: String): String? {
    val t = raw.trim()
    return t.takeIf { it.isNotEmpty() }
}

private fun parseTodoLines(raw: String): List<String> =
    raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

private fun isKnownCapsuleType(value: String): Boolean = CapsuleType.isValid(value)

private fun isKnownInputMethod(value: String): Boolean =
    value == InputMethodValues.VOICE ||
        value == InputMethodValues.MANUAL ||
        value == InputMethodValues.MIXED

private fun updateSyncStatusForWrite(contentMode: String, currentStatus: String): String =
    if (contentMode == ContentModeValues.NOTE && currentStatus == SyncStatusValues.SYNCED) {
        SyncStatusValues.PENDING_PUSH
    } else {
        currentStatus
    }

private fun parseCapsuleIdFromRemotePath(path: String): String? {
    // After DB v21, the remote filename is the capsule id itself.
    // e.g. "notes/abc123.md" -> "abc123"
    val name = path.substringAfterLast('/').substringBeforeLast('.')
    return name.takeIf { it.isNotEmpty() }
}

private const val MARKDOWN_MEDIA_REF_REGEX_PATTERN = "!\\[[^\\]]*\\]\\(minddump-media://([^\\)]+)\\)"
private val MARKDOWN_MEDIA_REF_REGEX = Regex(MARKDOWN_MEDIA_REF_REGEX_PATTERN)
private val WIKILINK_ATTACHMENT_REF_REGEX = Regex("!\\[\\[(attachments/[^\\]]+)\\]\\]")

private fun lineTextContainsDisallowedNoteMediaRef(text: String): Boolean =
    MARKDOWN_MEDIA_REF_REGEX.containsMatchIn(text) || WIKILINK_ATTACHMENT_REF_REGEX.containsMatchIn(text)
