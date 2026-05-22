package com.minddump.core.data

import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.local.CapsuleMediaItemDao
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
import com.minddump.core.data.media.CapsuleMediaManager
import com.minddump.core.data.sync.CapsuleSyncHelper
import com.minddump.core.data.todo.CapsuleTodoManager
import com.minddump.core.domain.ActiveCapsuleFirstMedia
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.domain.TodoItem
import com.minddump.core.domain.TodoProgress
import com.minddump.core.sync.core.JotBlock
import com.minddump.core.sync.core.JotBlockCodec
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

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
    private val jotBlockBuilder: JotBlockBuilder,
    private val capsuleMediaManager: CapsuleMediaManager,
    private val capsuleSyncHelper: CapsuleSyncHelper,
    private val capsuleTodoManager: CapsuleTodoManager,
) {

    // ---------------------------------------------------------------
    // Basic CRUD
    // ---------------------------------------------------------------

    fun observeActiveDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveDesc().map { list -> list.map { it.toDomain() } }

    fun observeActiveFavoritesDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveFavoritesDesc().map { list -> list.map { it.toDomain() } }

    fun observeDeletedDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeDeletedDesc().map { list -> list.map { it.toDomain() } }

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
            capsuleMediaManager.deleteAppLocalAttachmentFileIfUnreferenced(uri)
        }
    }

    suspend fun deleteHardAllArchived(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val archivedEntities = capsuleDao.observeDeletedDesc().first()
            archivedEntities.forEach { entity ->
                val mediaRows = mediaItemDao.listByCapsuleIdSync(entity.id)
                for (uri in mediaRows.map { it.uri }.distinct()) {
                    capsuleMediaManager.deleteAppLocalAttachmentFileIfUnreferenced(uri)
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
            capsuleMediaManager.deleteAppLocalAttachmentFileIfUnreferenced(uri)
        }
        n
    }

    // ---------------------------------------------------------------
    // Cross-cutting: Todo items grouped by capsule (overlay feed)
    // ---------------------------------------------------------------

    /** Todo lines grouped by capsule id for active TODO-mode capsules (overlay feed). */
    fun observeActiveTodoItemsByCapsule(): Flow<Map<String, List<TodoItem>>> =
        todoItemDao.observeTodoItemsForActiveTodoCapsules().map { entities ->
            entities.groupBy { it.capsuleId }.mapValues { (_, rows) ->
                rows.map { it.toDomain() }
            }
        }

    // ---------------------------------------------------------------
    // FNS sync support — delegated to CapsuleSyncHelper
    // ---------------------------------------------------------------

    suspend fun listPendingPushNoteCapsules(
        includeStaleLocalOnlyNotes: Boolean = false,
    ): List<FlashCapsule> = capsuleSyncHelper.listPendingPushNoteCapsules(includeStaleLocalOnlyNotes)

    suspend fun updateSyncStatus(id: String, status: String): Unit =
        capsuleSyncHelper.updateSyncStatus(id, status)

    suspend fun updateSyncStatusIfUpdatedAt(
        id: String,
        status: String,
        expectedUpdatedAt: Long,
    ): Boolean = capsuleSyncHelper.updateSyncStatusIfUpdatedAt(id, status, expectedUpdatedAt)

    suspend fun markNoteSyncedAfterPushIfUpdatedAt(
        id: String,
        expectedUpdatedAt: Long,
    ): Boolean = capsuleSyncHelper.markNoteSyncedAfterPushIfUpdatedAt(id, expectedUpdatedAt)

    suspend fun listPendingRemoteDeletions(): List<PendingRemoteDeletionEntity> =
        capsuleSyncHelper.listPendingRemoteDeletions()

    suspend fun deletePendingRemoteDeletion(id: Long): Unit =
        capsuleSyncHelper.deletePendingRemoteDeletion(id)

    /** Resolves vault-relative attachment path against [appFilesDir] if safe and present on disk. */
    fun localAttachmentFileForRemotePath(remotePath: String): File? =
        capsuleMediaManager.localAttachmentFileForRemotePath(remotePath)

    // ---------------------------------------------------------------
    // Todo items — delegated to CapsuleTodoManager
    // ---------------------------------------------------------------

    fun observeTodoItems(capsuleId: String): Flow<List<TodoItem>> =
        capsuleTodoManager.observeTodoItems(capsuleId)

    suspend fun listTodoItemsSync(capsuleId: String): List<TodoItem> =
        capsuleTodoManager.listTodoItemsSync(capsuleId)

    suspend fun replaceTodoItems(
        capsuleId: String,
        lines: List<TodoLineDraft>,
        capsuleType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val oldMedia = mediaItemDao.listByCapsuleIdSync(capsuleId)
        val result = capsuleTodoManager.replaceTodoItems(capsuleId, lines, capsuleType)
        if (result.isSuccess) {
            mediaItemDao.deleteByCapsuleId(capsuleId)
            for (uri in oldMedia.map { it.uri }.distinct()) {
                capsuleMediaManager.deleteAppLocalAttachmentFileIfUnreferenced(uri)
            }
        }
        result
    }

    suspend fun toggleTodoItemDone(itemId: Long, isDone: Boolean): Result<Unit> =
        capsuleTodoManager.toggleTodoItemDone(itemId, isDone)

    fun observeTodoProgress(capsuleId: String): Flow<TodoProgress> =
        capsuleTodoManager.observeTodoProgress(capsuleId)

    fun observeTodoProgressAll(): Flow<Map<String, TodoProgress>> =
        capsuleTodoManager.observeTodoProgressAll()

    suspend fun convertTodoCapsuleToNote(
        capsuleId: String,
        newCapsuleType: String,
    ): Result<Unit> = capsuleTodoManager.convertTodoCapsuleToNote(capsuleId, newCapsuleType)

    // ---------------------------------------------------------------
    // Media items — delegated to CapsuleMediaManager
    // ---------------------------------------------------------------

    fun observeMediaItems(capsuleId: String): Flow<List<CapsuleMediaItem>> =
        capsuleMediaManager.observeMediaItems(capsuleId)

    suspend fun addMedia(
        capsuleId: String,
        fileUri: String,
        mimeType: String,
        sizeBytes: Long? = null,
    ): Result<CapsuleMediaItem> = capsuleMediaManager.addMedia(capsuleId, fileUri, mimeType, sizeBytes)

    suspend fun listMediaItemsSync(capsuleId: String): List<CapsuleMediaItem> =
        capsuleMediaManager.listMediaItemsSync(capsuleId)

    suspend fun removeMediaItem(mediaId: Long): Result<Unit> =
        capsuleMediaManager.removeMediaItem(mediaId)

    fun observeActiveFirstMedia(): Flow<Map<String, ActiveCapsuleFirstMedia>> =
        capsuleMediaManager.observeActiveFirstMedia()

    suspend fun listAllMediaWithRemotePath(): List<CapsuleMediaItem> =
        capsuleMediaManager.listAllMediaWithRemotePath()

    suspend fun listAttachmentFilesForFnsSync(
        capsuleIds: Collection<String>,
    ): List<Pair<String, File>> = capsuleMediaManager.listAttachmentFilesForFnsSync(capsuleIds)

    suspend fun listAllAttachmentFileMetasForInitialSync(): List<Pair<String, File>> =
        capsuleMediaManager.listAllAttachmentFileMetasForInitialSync()

    suspend fun markPendingPushAfterAttachmentUploadFailure(
        capsuleIds: Collection<String>,
    ): Unit = capsuleSyncHelper.markPendingPushAfterAttachmentUploadFailure(capsuleIds)

    suspend fun findActiveNoteByRemotePath(path: String): FlashCapsule? =
        withContext(Dispatchers.IO) {
            val id = jotBlockBuilder.parseCapsuleIdFromRemotePath(path) ?: return@withContext null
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
        capsuleMediaManager.capsuleAttachmentPathsForOutboundWikilinks(entity.id)
        val mediaItems = mediaItemDao.listByCapsuleIdSync(entity.id)
        jotBlockBuilder.buildJotBlockForOutbound(entity, mediaItems, path, useFixedTag, fixedTag)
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
        val dayKey = jotBlockBuilder.jotDayKeyFromRemotePath(path, notePathPrefix, filenameFormat)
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
                val remoteUpdatedAtMs = jotBlockBuilder.parseJotTimestampToMillis(block.updatedAt)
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
                    val derivedTypeAndTags = jotBlockBuilder.deriveInboundCapsuleTypeAndTagsJson(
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
                val derivedTypeAndTags = jotBlockBuilder.deriveInboundCapsuleTypeAndTagsJson(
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
            capsuleMediaManager.applyInboundAttachmentRemotePathsIfNeeded(block.id, block.attachments, now)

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
        val dayKey = jotBlockBuilder.jotDayKeyFromRemotePath(path, notePathPrefix, filenameFormat)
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
    suspend fun getMediaByRemotePath(capsuleId: String, remotePath: String): CapsuleMediaItem? =
        capsuleMediaManager.getMediaByRemotePath(capsuleId, remotePath)

    /** Inserts a placeholder media item for a pending download. */
    suspend fun insertPlaceholderMedia(
        capsuleId: String,
        remotePath: String,
        mime: String,
    ) = capsuleMediaManager.insertPlaceholderMedia(capsuleId, remotePath, mime)

    /** Updates a media item after it has been downloaded. */
    suspend fun updateMediaAfterDownload(
        capsuleId: String,
        remotePath: String,
        localFile: File,
        mimeType: String,
        width: Int?,
        height: Int?,
        sizeBytes: Long,
    ) = capsuleMediaManager.updateMediaAfterDownload(capsuleId, remotePath, localFile, mimeType, width, height, sizeBytes)
}

// ---------------------------------------------------------------
// Internal extension / helper functions
// ---------------------------------------------------------------

internal fun FlashCapsuleEntity.toDomain(): FlashCapsule = FlashCapsule(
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

internal fun TodoItemEntity.toDomain(): TodoItem = TodoItem(
    id = id,
    capsuleId = capsuleId,
    content = content,
    sortOrder = sortOrder,
    isDone = isDone,
    doneAt = doneAt,
)

internal fun isKnownCapsuleType(value: String): Boolean = CapsuleType.isValid(value)

internal fun updateSyncStatusForWrite(contentMode: String, currentStatus: String): String =
    if (contentMode == ContentModeValues.NOTE && currentStatus == SyncStatusValues.SYNCED) {
        SyncStatusValues.PENDING_PUSH
    } else {
        currentStatus
    }

internal const val MARKDOWN_MEDIA_REF_REGEX_PATTERN = "!\\[[^\\]]*\\]\\(minddump-media://([^\\)]+)\\)"
internal val MARKDOWN_MEDIA_REF_REGEX = Regex(MARKDOWN_MEDIA_REF_REGEX_PATTERN)
internal val WIKILINK_ATTACHMENT_REF_REGEX = Regex("!\\[\\[(attachments/[^\\]]+)\\]\\]")

internal fun lineTextContainsDisallowedNoteMediaRef(text: String): Boolean =
    MARKDOWN_MEDIA_REF_REGEX.containsMatchIn(text) || WIKILINK_ATTACHMENT_REF_REGEX.containsMatchIn(text)

// ---------------------------------------------------------------
// Private helper functions (inlined from CapsuleCrud)
// ---------------------------------------------------------------

private fun trimmedNonBlankContent(raw: String): String? {
    val t = raw.trim()
    return t.takeIf { it.isNotEmpty() }
}

private fun parseTodoLines(raw: String): List<String> =
    raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

private fun isKnownInputMethod(value: String): Boolean =
    value == InputMethodValues.VOICE ||
        value == InputMethodValues.MANUAL ||
        value == InputMethodValues.MIXED
