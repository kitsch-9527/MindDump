package com.minddump.core.data

import com.minddump.core.data.local.CapsuleListItemRow
import com.minddump.core.data.local.CapsuleDateCountRow
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TriggerSourceValues
import com.minddump.core.data.todo.TaskLine
import com.minddump.core.data.todo.TaskLines
import com.minddump.core.data.todo.TodoCapsuleNotOrangeException
import com.minddump.core.data.todo.TodoIndexException
import com.minddump.core.data.todo.TodoProjection
import com.minddump.core.data.todo.TodoTextMismatchException
import com.minddump.core.data.media.AttachmentStore
import com.minddump.core.data.media.MediaCaptionJson
import com.minddump.core.domain.ActiveCapsuleFirstMedia
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.domain.MediaThumbnail
import com.minddump.core.domain.TodoItem
import com.minddump.core.domain.TodoProgress
import java.io.File
import java.net.URI
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** One persisted todo line when inserting or replacing capsule todo items. */
data class TodoLineDraft(
    val text: String,
    val isDone: Boolean,
)

/**
 * One draft media item selected in NOTE mode.
 *
 * DB v24（anzhuo）：媒体写入路径经 [AttachmentStore] 落库（SHA-256 去重）——
 * [uri] 若指向 `attachments/` 之外的 `file://` 源（相机/浮层临时文件），仓库在写入前
 * 自动 stage 为去重后的本地附件 URI；`attachments/` 内的 URI（调用方已经 stage 过）
 * 与非 `file://` URI 原样保留。[tempRef] 仅作为调用方侧的临时身份标识，不落库。
 */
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

class CapsuleSaveConflictException(val current: FlashCapsule) : Exception("conflict_capsule_updated")

/** 带基线保存的入参（25 号 X3 / X6）。 */
data class CapsuleSaveDraft(
    val id: String?,
    val content: String,
    val capsuleType: String,
    val inputMethod: String,
    val source: String,
    val attributionSource: String? = null,
    /** null = 不触碰媒体轨；非 null（含空表）= 整体替换。 */
    val mediaItems: List<MediaDraft>? = null,
    /** 上次同步到的正文原文；非 null 时做基线校验（X6），不符即拒绝。 */
    val baseContent: String? = null,
)

sealed interface CapsuleSaveOutcome {
    data class Saved(val capsule: FlashCapsule) : CapsuleSaveOutcome
    data class Conflict(val current: FlashCapsule) : CapsuleSaveOutcome
}

/** 一次待办变换实际改动的行（`dataChanged{reason:"todo"}` 载荷）。 */
data class TodoChange(
    val capsuleId: String,
    val ordinal: Int,
    val done: Boolean,
    val text: String,
)

/** 启动期投影修复的结果（25 号 §10）。 */
data class TodoProjectionRepairReport(
    val scanned: Int,
    /** 正文被改写（回填 / TODO 模式转换）的胶囊。 */
    val contentRewritten: List<String>,
    /** 待办行被重新对齐（含清空）的胶囊。 */
    val rowsRealigned: List<String>,
)

/**
 * DB 事务边界。生产环境由 DI 提供 [androidx.room.withTransaction] 实现；
 * 独立于 MindDumpDatabase 注入是为了纯 JVM 单测可在无 Room 环境下直通。
 */
interface DbTransactionRunner {
    suspend fun <R> inTransaction(block: suspend () -> R): R

    companion object {
        /** 直通实现（单测用）：不开事务。 */
        fun passthrough(): DbTransactionRunner = object : DbTransactionRunner {
            override suspend fun <R> inTransaction(block: suspend () -> R): R = block()
        }
    }
}

@Singleton
class CapsuleRepository @Inject constructor(
    private val capsuleDao: FlashCapsuleDao,
    private val todoItemDao: TodoItemDao,
    private val mediaItemDao: CapsuleMediaItemDao,
    private val attachmentStore: AttachmentStore,
    private val appFilesDir: File,
    private val shouldAutoCleanupImages: () -> Boolean = { true },
    private val transactionRunner: DbTransactionRunner = DbTransactionRunner.passthrough(),
) {

    fun observeActiveDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveDesc().map { list -> list.map { it.toDomain() } }

    fun observeActiveFavoritesDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveFavoritesDesc().map { list -> list.map { it.toDomain() } }

    /** Todo lines grouped by capsule id for active TODO-mode capsules (overlay feed). */
    fun observeActiveTodoItemsByCapsule(): Flow<Map<String, List<TodoItem>>> =
        todoItemDao.observeTodoItemsForActiveTodoCapsules().map { entities ->
            entities.groupBy { it.capsuleId }.mapValues { (_, rows) ->
                rows.map { it.toDomain() }
            }
        }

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
            val entity =
                FlashCapsuleEntity(
                    id = id,
                    content = content,
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    triggerSource = source,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    contentMode = ContentModeValues.NOTE,
                )
            transactionRunner.inTransaction {
                capsuleDao.insert(entity)
                syncTodoProjection(id, capsuleType, content, now)
            }
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 25 号注：旧模型遗留（世界 A 浮层 / 早期双轨），生产已无调用方或仅旧代码编译依赖；
     * 不要在新代码里调用，更不要经此写 `capsule_todo_items`（I2）。
     * 正文是无标记纯文本行、行是真相（`contentMode=TODO`）；产物由启动修复 M4 转为任务行。
     */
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

    suspend fun softDeleteById(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = capsuleDao.getById(id) ?: return@withContext Result.failure(CapsuleNotFoundException(id))
        if (existing.deletedAt != null) {
            return@withContext Result.failure(CapsuleNotFoundException(id))
        }
        val rows = capsuleDao.softDelete(id, deletedAt = now, updatedAt = now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    /**
     * Insert or update a draft row (overlay debounce / idle save). Empty [rawContent] returns
     * [Result.success] with the current id and performs no write.
     */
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
                val entity =
                    FlashCapsuleEntity(
                        id = newId,
                        content = content,
                        capsuleType = capsuleType,
                        inputMethod = inputMethod,
                        triggerSource = source,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                        contentMode = ContentModeValues.NOTE,
                    )
                transactionRunner.inTransaction {
                    capsuleDao.insert(entity)
                    syncTodoProjection(newId, capsuleType, content, now)
                }
                Result.success(newId)
            } else {
                val existing = capsuleDao.getById(id)
                    ?: return@withContext Result.failure(CapsuleNotFoundException(id))
                val now = System.currentTimeMillis()
                val updated =
                    existing.copy(
                        content = content,
                        capsuleType = capsuleType,
                        inputMethod = inputMethod,
                        updatedAt = now,
                    )
                val rows = transactionRunner.inTransaction {
                    capsuleDao.update(updated).also { syncTodoProjection(id, capsuleType, content, now) }
                }
                if (rows == 0) Result.failure(CapsuleNotFoundException(id))
                else {
                    Result.success(id)
                }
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
            val updated =
                existing.copy(
                    content = content,
                    capsuleType = capsuleType,
                    updatedAt = now,
                )
            val rows = transactionRunner.inTransaction {
                capsuleDao.update(updated).also { syncTodoProjection(id, capsuleType, content, now) }
            }
            if (rows == 0) Result.failure(CapsuleNotFoundException(id))
            else {
                Result.success(Unit)
            }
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

    suspend fun deleteHardById(id: String) = withContext(Dispatchers.IO) {
        val mediaRows = mediaItemDao.listByCapsuleIdSync(id)
        capsuleDao.getById(id)?.voiceRecordingPath?.let { path ->
            runCatching { File(path).delete() }
        }
        capsuleDao.deleteById(id)
        purgeOrphanLocalAttachmentFilesFullyRemoved(mediaRows)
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

    /** 全量语音 WAV 路径（含回收站行）：孤儿产物清理白名单（VoicePcmHelper.cleanupOrphanWav）。 */
    suspend fun listAllVoiceRecordingPaths(): List<String> =
        withContext(Dispatchers.IO) { capsuleDao.listAllVoiceRecordingPaths() }

    /**
     * S4：inputMethod 显式补写。upsertCapsuleWithTodos 的草稿更新轨（updateExisting）
     * 不落 inputMethod——语音录入保存到既有草稿（如插图草稿）时经此修正为 voice/mixed。
     */
    suspend fun updateInputMethod(id: String, inputMethod: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!isKnownInputMethod(inputMethod)) {
                return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
            }
            val now = System.currentTimeMillis()
            val rows = capsuleDao.updateInputMethod(id, inputMethod, now)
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

    fun observeDeletedDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeDeletedDesc().map { list -> list.map { it.toDomain() } }

    // ── α2：日期聚合 + 按日分页轻量 DTO（桥接层专用，避免全表拉取） ────────────────

    fun observeActiveDateCounts(): Flow<List<CapsuleDateCountRow>> =
        capsuleDao.observeActiveDateCounts()

    fun observeDeletedDateCounts(): Flow<List<CapsuleDateCountRow>> =
        capsuleDao.observeDeletedDateCounts()

    suspend fun listActiveItemsByDate(
        dayStartMillis: Long,
        dayEndMillis: Long,
        limit: Int,
        offset: Int,
    ): List<CapsuleListItemRow> = withContext(Dispatchers.IO) {
        capsuleDao.listActiveItemsByDate(dayStartMillis, dayEndMillis, limit, offset)
    }

    suspend fun listDeletedItemsByDate(
        dayStartMillis: Long,
        dayEndMillis: Long,
        limit: Int,
        offset: Int,
    ): List<CapsuleListItemRow> = withContext(Dispatchers.IO) {
        capsuleDao.listDeletedItemsByDate(dayStartMillis, dayEndMillis, limit, offset)
    }

    suspend fun restoreById(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = capsuleDao.restore(id, now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id)) else Result.success(Unit)
    }

    /** Permanently removes soft-deleted capsules whose [FlashCapsuleEntity.deletedAt] is older than cutoff. */
    suspend fun purgeSoftDeletedOlderThan(retentionMillis: Long): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionMillis
        val (n, doomedMedia) = transactionRunner.inTransaction {
            val doomedIds = capsuleDao.listIdsSoftDeletedBefore(cutoff)
            val mediaRows = doomedIds.flatMap { mediaItemDao.listByCapsuleIdSync(it) }
            capsuleDao.purgeSoftDeletedBefore(cutoff) to mediaRows
        }
        purgeOrphanLocalAttachmentFilesFullyRemoved(doomedMedia)
        n
    }

    /**
     * Manual maintenance: scans app-private `attachments/` and removes files that are no longer
     * referenced by any media row.
     *
     * Returns deleted file count.
     */
    suspend fun cleanupOrphanLocalAttachmentFiles(): Int = withContext(Dispatchers.IO) {
        val root = File(appFilesDir, "attachments")
        if (!root.isDirectory) return@withContext 0
        var deleted = 0
        root.walkTopDown().forEach { f ->
            if (!f.isFile) return@forEach
            val uri = f.toURI().toString()
            if (mediaItemDao.countByUri(uri) != 0) return@forEach
            if (runCatching { f.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
        deleted
    }

    fun observeTodoItems(capsuleId: String): Flow<List<TodoItem>> =
        todoItemDao.observeByCapsuleId(capsuleId).map { rows -> rows.map { it.toDomain() } }

    suspend fun listTodoItemsSync(capsuleId: String): List<TodoItem> = withContext(Dispatchers.IO) {
        todoItemDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
    }

    fun observeMediaItems(capsuleId: String): Flow<List<CapsuleMediaItem>> =
        mediaItemDao.observeByCapsuleId(capsuleId).map { rows -> rows.map { it.toDomain() } }

    /** 活跃胶囊的全量媒体 map（27 号：面板图片标/图注/查看层单数据源）。 */
    fun observeActiveMedia(): Flow<Map<String, List<CapsuleMediaItem>>> =
        mediaItemDao.observeAllMediaForActiveCapsules().map { rows ->
            rows.map { it.toDomain() }.groupBy { it.capsuleId }
        }

    fun observeActiveFirstMedia(): Flow<Map<String, ActiveCapsuleFirstMedia>> =
        mediaItemDao.observeFirstMediaForActiveCapsules().map { rows ->
            rows.associate {
                it.capsuleId to ActiveCapsuleFirstMedia(uri = it.uri)
            }
        }

    /**
     * Up to [limitPerCapsule] image-type media URIs per active capsule (mime starts with `"image/"`).
     */
    fun observeActiveHomeListMediaThumbnails(limitPerCapsule: Int = 3): Flow<Map<String, List<MediaThumbnail>>> =
        mediaItemDao.observeMediaForActiveCapsules().map { rows ->
            rows
                .groupBy { it.capsuleId }
                .mapValues { (_, mediaRows) ->
                    mediaRows
                        .asSequence()
                        .filter { it.mimeType.startsWith("image/") }
                        .take(limitPerCapsule)
                        .map {
                            MediaThumbnail(
                                uri = it.uri,
                                mimeType = it.mimeType,
                            )
                        }
                        .toList()
                }
        }

    suspend fun listMediaItemsSync(capsuleId: String): List<CapsuleMediaItem> = withContext(Dispatchers.IO) {
        mediaItemDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
    }

    suspend fun replaceMediaItems(
        capsuleId: String,
        items: List<MediaDraft>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val resolved = resolveMediaDrafts(items)
        runCatching {
            transactionRunner.inTransaction {
                val existing = capsuleDao.getById(capsuleId) ?: throw CapsuleNotFoundException(capsuleId)
                if (existing.contentMode == ContentModeValues.TODO) {
                    throw IllegalStateException("todo_mode_media_not_supported")
                }
                val now = System.currentTimeMillis()
                val replaceRes = replaceMediaItemsInternal(capsuleId, resolved, now)
                val rows =
                    capsuleDao.update(
                        existing.copy(
                            updatedAt = now,
                        ),
                    )
                if (rows == 0) throw CapsuleNotFoundException(capsuleId)
                replaceRes
            }
        }.fold(
            onSuccess = { result ->
                runPostReplaceMediaGc(result)
                Result.success(Unit)
            },
            onFailure = { Result.failure(it) },
        )
    }

    /**
     * 待办卡「截图」补图的先判（v4 增补 Q25/T6）：目标胶囊为 TODO 模式时拒收图片附件（D9），
     * 侧边栏不隐藏、不截屏，直接 toast。`appendMediaItems` 内的同一判定保留为并发兜底。
     */
    suspend fun isTodoModeCapsule(capsuleId: String): Boolean = withContext(Dispatchers.IO) {
        capsuleDao.getById(capsuleId)?.contentMode == ContentModeValues.TODO
    }

    suspend fun appendMediaItems(
        capsuleId: String,
        items: List<MediaDraft>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        if (existing.contentMode == ContentModeValues.TODO) {
            return@withContext Result.failure(IllegalStateException("todo_mode_media_not_supported"))
        }
        val now = System.currentTimeMillis()
        val resolved = resolveMediaDrafts(items)
        val baseOrder = mediaItemDao.listByCapsuleIdSync(capsuleId).size
        val append = normalizeMediaDrafts(resolved).mapIndexed { index, item ->
            item.copy(sortOrder = baseOrder + index)
        }
        if (append.isNotEmpty()) {
            mediaItemDao.insertAll(
                append.map { draft ->
                    CapsuleMediaItemEntity(
                        capsuleId = capsuleId,
                        uri = draft.uri,
                        mimeType = draft.mimeType,
                        width = draft.width,
                        height = draft.height,
                        sizeBytes = draft.sizeBytes,
                        sortOrder = draft.sortOrder,
                        createdAt = now,
                        updatedAt = now,
                    )
                },
            )
            capsuleDao.update(
                existing.copy(
                    updatedAt = now,
                ),
            )
        }
        Result.success(Unit)
    }

    /**
     * 截图随手记图注写路径（27 号 Q19/Q20）：extensions caption 键读改写 + **正文同步**。
     *
     * 主页卡片标题、侧边栏药丸与详情编辑器都以**胶囊正文**为展示源，而详情编辑器只渲染
     * 正文 markdown（mediaItems 行本身不渲染）——图注只写附件 extensions 时任何界面都看不到，
     * 截图不以 `![](/media/<name>)` 内联进正文时详情页无图（2026-11-29 真机用户报告）。
     * 因此 triggerSource = [TriggerSourceValues.SIDEBAR_SCREENSHOT] 的截图随手记写图注时
     * 同步改写正文 =（caption 非空 ? caption : [fallbackText]）+ 内联图片行；
     * 其余来源（截图存入已有胶囊的附件行图注等）只写 extensions，不动正文。
     */
    suspend fun setScreenshotCaption(
        capsuleId: String,
        mediaId: Long,
        caption: String?,
        fallbackText: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val capsule = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        val media = mediaItemDao.getById(mediaId)
        if (media == null || media.capsuleId != capsuleId) {
            return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        }
        val now = System.currentTimeMillis()
        val nextExtensions = if (caption == null) {
            MediaCaptionJson.remove(media.extensions)
        } else {
            MediaCaptionJson.merge(media.extensions, caption)
        }
        val nextContent = if (capsule.triggerSource == TriggerSourceValues.SIDEBAR_SCREENSHOT) {
            screenshotNoteContent(caption, fallbackText, media.uri)
        } else {
            null
        }
        runCatching {
            transactionRunner.inTransaction {
                mediaItemDao.updateExtensions(mediaId, nextExtensions, now)
                capsuleDao.update(
                    if (nextContent != null) {
                        capsule.copy(content = nextContent, updatedAt = now)
                    } else {
                        capsule.copy(updatedAt = now)
                    },
                )
            }
            Result.success(Unit)
        }.getOrElse { Result.failure(it) }
    }

    /** 截图随手记正文 =（图注 ?: 回退文案）+ 内联图片行；文案段为空的兜底由调用方保证。 */
    private fun screenshotNoteContent(caption: String?, fallbackText: String, mediaUri: String): String =
        listOfNotNull(
            caption?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackText.trim(),
            inlineMediaMarkdown(mediaUri),
        ).filter { it.isNotEmpty() }.joinToString("\n\n")

    /**
     * 附件库内文件 → `![](/media/<name>)`（与 MindDumpWebBridge.sameOriginMediaUrl 同规则，
     * WebView 的 /media/ PathHandler 只映射 `filesDir/attachments/`）。
     * 附件库外的 URI（stage 失败回落 cacheDir 原文件）不生成——渲染不了的地址不得进正文。
     */
    private fun inlineMediaMarkdown(uriString: String): String? {
        val u = uriString.trim()
        if (u.isEmpty()) return null
        // 行 uri 两种拼写：stage 后的绝对路径（无 scheme）与未 stage 的 file:/// 临时文件
        val path = if (u.startsWith("/")) {
            u
        } else {
            try {
                URI(u).path
            } catch (_: Exception) {
                return null
            } ?: return null
        }
        val target = try {
            File(path).canonicalFile
        } catch (_: Exception) {
            return null
        }
        val attachmentsRoot = try {
            File(appFilesDir, "attachments").canonicalFile
        } catch (_: Exception) {
            return null
        }
        val rootPath = attachmentsRoot.path
        if (target.path == rootPath || !target.path.startsWith(rootPath + File.separator)) return null
        val name = target.path.removePrefix(rootPath + File.separator)
        val encoded = runCatching { java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20") }
            .getOrNull() ?: return null
        return "![](/media/$encoded)"
    }

    suspend fun removeMediaItem(mediaId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val row = mediaItemDao.getById(mediaId)
            ?: return@withContext Result.failure(IllegalStateException("media_item_not_found:$mediaId"))
        val uri = row.uri
        runCatching {
            transactionRunner.inTransaction {
                val now = System.currentTimeMillis()
                check(mediaItemDao.deleteById(mediaId) != 0) { "media_item_not_found:$mediaId" }
                capsuleDao.getById(row.capsuleId)?.let { cap ->
                    capsuleDao.update(cap.copy(updatedAt = now))
                }
            }
        }.fold(
            onSuccess = {
                deleteAppLocalAttachmentFileIfUnreferenced(uri)
                Result.success(Unit)
            },
            onFailure = { Result.failure(it) },
        )
    }

    suspend fun renderMarkdownWithMedia(capsuleId: String): Result<String> = withContext(Dispatchers.IO) {
        val capsule = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        Result.success(capsule.content)
    }

    suspend fun validateMarkdownMediaReferences(
        content: String,
        capsuleId: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        Result.success(Unit)
    }

    suspend fun upsertNoteWithMedia(
        id: String?,
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
        items: List<MediaDraft>,
    ): Result<String> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
            ?: return@withContext Result.failure(EmptyCapsuleContentException())
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        val resolved = resolveMediaDrafts(items)
        runCatching {
            val (capsuleId, replaceGc) = transactionRunner.inTransaction {
                val now = System.currentTimeMillis()
                if (id == null) {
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
                            contentMode = ContentModeValues.NOTE,
                        ),
                    )
                    val replaceRes = replaceMediaItemsInternal(newId, resolved, now)
                    val existing = capsuleDao.getById(newId) ?: throw CapsuleNotFoundException(newId)
                    val rows =
                        capsuleDao.update(
                            existing.copy(
                                content = content,
                                updatedAt = now,
                                contentMode = ContentModeValues.NOTE,
                            ),
                        )
                    if (rows == 0) throw CapsuleNotFoundException(newId)
                    syncTodoProjection(newId, capsuleType, content, now)
                    newId to replaceRes
                } else {
                    val existing = capsuleDao.getById(id) ?: throw CapsuleNotFoundException(id)
                    val replaceRes = replaceMediaItemsInternal(id, resolved, now)
                    val rows =
                        capsuleDao.update(
                            existing.copy(
                                content = content,
                                capsuleType = capsuleType,
                                inputMethod = inputMethod,
                                triggerSource = source,
                                updatedAt = now,
                                contentMode = ContentModeValues.NOTE,
                            ),
                        )
                    if (rows == 0) throw CapsuleNotFoundException(id)
                    syncTodoProjection(id, capsuleType, content, now)
                    id to replaceRes
                }
            }
            runPostReplaceMediaGc(replaceGc)
            capsuleId
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(it) },
        )
    }

    // ── 25 号：单一写入口（正文变换 / 带基线保存 / 投影同步 / 存量修复）──────────

    /**
     * A 类写入口 · 正文变换（25 号 X3）：事务内读**最新**胶囊，[transform] 基于它给出新正文；
     * 返回 null 表示无变化（不写、不发事件）。待办投影在同一事务内同步。
     */
    suspend fun transformContent(
        id: String,
        transform: (FlashCapsule) -> String?,
    ): Result<FlashCapsule?> = withContext(Dispatchers.IO) {
        runCatching {
            transactionRunner.inTransaction {
                val existing = capsuleDao.getById(id) ?: throw CapsuleNotFoundException(id)
                val next = transform(existing.toDomain()) ?: return@inTransaction null
                if (next == existing.content) return@inTransaction null
                val now = System.currentTimeMillis()
                val updated = existing.copy(content = next, updatedAt = now)
                capsuleDao.update(updated)
                syncTodoProjection(id, updated.capsuleType, next, now)
                updated.toDomain()
            }
        }
    }

    /**
     * 勾掉 / 撤销待办（25 号 X4）：按（胶囊，序号）寻址，可带点击时的行文本做校验。
     * 已是目标态返回 `Result.success(null)`（W2 幂等）；写成功后发布 `todoChanged`。
     */
    suspend fun setTodoDone(
        id: String,
        ordinal: Int,
        done: Boolean,
        expectedText: String? = null,
    ): Result<TodoChange?> = withContext(Dispatchers.IO) {
        var lineText = ""
        val outcome = transformContent(id) { capsule ->
            if (capsule.capsuleType != CapsuleTypeValues.ORANGE) throw TodoCapsuleNotOrangeException(id)
            val line = TaskLines.parse(capsule.content).getOrNull(ordinal) ?: throw TodoIndexException(ordinal)
            if (expectedText != null && line.text != expectedText.trim()) throw TodoTextMismatchException()
            lineText = line.text
            if (line.done == done) null else TaskLines.setDone(capsule.content, ordinal, done)
        }
        val change = outcome.getOrNull()?.let { TodoChange(id, ordinal, done, lineText) }
        if (change != null) OverlayDataEvents.todoChanged.tryEmit(listOf(change))
        outcome.map { change }
    }

    /**
     * B 类写入口 · 带基线保存（25 号 X3 / X6）：正文、类型、输入法、来源行、媒体轨一段事务落库，
     * 待办投影同步。`baseContent` 非空且与库内正文不同 → [CapsuleSaveOutcome.Conflict]，不写。
     */
    suspend fun saveCapsule(draft: CapsuleSaveDraft): Result<CapsuleSaveOutcome> =
        withContext(Dispatchers.IO) {
            val content = trimmedNonBlankContent(draft.content)
                ?: return@withContext Result.failure(EmptyCapsuleContentException())
            if (!isKnownCapsuleType(draft.capsuleType)) {
                return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:${draft.capsuleType}"))
            }
            if (!isKnownInputMethod(draft.inputMethod)) {
                return@withContext Result.failure(IllegalArgumentException("unknown_input_method:${draft.inputMethod}"))
            }
            val draftId = draft.id?.takeIf { it.isNotBlank() }
            val touchMedia = draft.mediaItems != null
            runCatching {
                val resolved = if (touchMedia) resolveMediaDrafts(draft.mediaItems.orEmpty()) else emptyList()
                var mediaResult: ReplaceMediaResult? = null
                val outcome = transactionRunner.inTransaction {
                    val now = System.currentTimeMillis()
                    if (draftId == null) {
                        val newId = UUID.randomUUID().toString()
                        capsuleDao.insert(
                            FlashCapsuleEntity(
                                id = newId,
                                content = content,
                                capsuleType = draft.capsuleType,
                                inputMethod = draft.inputMethod,
                                triggerSource = draft.source,
                                createdAt = now,
                                updatedAt = now,
                                deletedAt = null,
                                contentMode = ContentModeValues.NOTE,
                            ),
                        )
                        if (touchMedia) mediaResult = replaceMediaItemsInternal(newId, resolved, now)
                        syncTodoProjection(newId, draft.capsuleType, content, now)
                        CapsuleSaveOutcome.Saved(capsuleDao.getById(newId)!!.toDomain())
                    } else {
                        val existing = capsuleDao.getById(draftId) ?: throw CapsuleNotFoundException(draftId)
                        if (draft.baseContent != null && draft.baseContent != existing.content) {
                            return@inTransaction CapsuleSaveOutcome.Conflict(existing.toDomain())
                        }
                        val rows =
                            capsuleDao.update(
                                existing.copy(
                                    content = content,
                                    capsuleType = draft.capsuleType,
                                    inputMethod = draft.inputMethod,
                                    updatedAt = now,
                                    contentMode = ContentModeValues.NOTE,
                                ),
                            )
                        if (rows == 0) throw CapsuleNotFoundException(draftId)
                        if (draft.attributionSource != null) {
                            capsuleDao.updateAttributionSource(draftId, draft.attributionSource)
                        }
                        if (touchMedia) mediaResult = replaceMediaItemsInternal(draftId, resolved, now)
                        syncTodoProjection(draftId, draft.capsuleType, content, now)
                        CapsuleSaveOutcome.Saved(capsuleDao.getById(draftId)!!.toDomain())
                    }
                }
                mediaResult?.let { runPostReplaceMediaGc(it) }
                outcome
            }
        }

    /**
     * 存量修复（25 号 §10，M1–M6）：每次启动幂等重跑。**只回填、不删除任何待办文本**；
     * 正文与行不一致时一律以正文为准重新投影。
     */
    suspend fun repairTodoProjection(): Result<TodoProjectionRepairReport> = withContext(Dispatchers.IO) {
        runCatching {
            val rewritten = ArrayList<String>()
            val realigned = ArrayList<String>()
            val all = capsuleDao.listAllSync()
            for (capsule in all) {
                var content = capsule.content
                var mode = capsule.contentMode
                val rows = todoItemDao.listByCapsuleIdSync(capsule.id)
                    .sortedWith(compareBy({ it.sortOrder }, { it.id }))

                // M4：旧待办模式胶囊（正文是无标记纯文本行）→ 行转任务行，转 NOTE
                if (mode == ContentModeValues.TODO) {
                    val plainLines = content.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                    if (plainLines.isNotEmpty()) {
                        content = TaskLines.toTaskLines(
                            plainLines.mapIndexed { i, text -> text to (rows.getOrNull(i)?.isDone == true) },
                        )
                    }
                    mode = ContentModeValues.NOTE
                }

                // M1 / M6：行文本在正文任务行里找不到 → 回填到正文末尾
                val bodyTexts = TaskLines.parse(content).map { it.text }.toMutableList()
                for (row in rows) {
                    val text = row.content.trim()
                    if (text.isEmpty()) continue
                    val at = bodyTexts.indexOfFirst { it == text }
                    if (at >= 0) bodyTexts.removeAt(at) else content = TaskLines.add(content, text, row.isDone)
                }

                val nextContent = content
                val nextMode = mode
                transactionRunner.inTransaction {
                    val now = System.currentTimeMillis()
                    if (nextContent != capsule.content || nextMode != capsule.contentMode) {
                        capsuleDao.update(
                            capsule.copy(content = nextContent, contentMode = nextMode, updatedAt = now),
                        )
                        rewritten += capsule.id
                    }
                    if (syncTodoProjection(capsule.id, capsule.capsuleType, nextContent, now)) {
                        realigned += capsule.id
                    }
                }
            }
            TodoProjectionRepairReport(scanned = all.size, contentRewritten = rewritten, rowsRealigned = realigned)
        }
    }

    /**
     * I1 的唯一执行点：让 `capsule_todo_items` 等于正文的投影（25 号 §6.3）。
     * 必须与写胶囊在同一事务内调用；返回是否有行被改动。
     */
    private fun syncTodoProjection(capsuleId: String, capsuleType: String, content: String, now: Long): Boolean {
        val plan = TodoProjection.plan(
            capsuleId = capsuleId,
            existing = todoItemDao.listByCapsuleIdSync(capsuleId),
            target = TodoProjection.target(capsuleType, content),
            now = now,
        )
        if (plan.isEmpty) return false
        plan.deleteIds.forEach { todoItemDao.deleteById(it) }
        plan.updates.forEach { todoItemDao.updateRow(it) }
        if (plan.inserts.isNotEmpty()) todoItemDao.insertAll(plan.inserts)
        return true
    }

    suspend fun updateExistingNoteWithMedia(
        id: String,
        rawContent: String,
        capsuleType: String,
        items: List<MediaDraft>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(id)
            ?: return@withContext Result.failure(CapsuleNotFoundException(id))
        upsertNoteWithMedia(
            id = id,
            rawContent = rawContent,
            capsuleType = capsuleType,
            inputMethod = existing.inputMethod,
            source = existing.triggerSource,
            items = items,
        ).map { Unit }
    }

    /**
     * 25 号注：旧模型遗留（世界 A 浮层 / 早期双轨），生产已无调用方或仅旧代码编译依赖；
     * 不要在新代码里调用，更不要经此写 `capsule_todo_items`（I2）。
     * 会把正文覆盖成无标记纯文本行。
     */
    @Deprecated("25 号 X9：待办模式已退役，待办写入统一走 saveCapsule / transformContent")
    suspend fun replaceTodoItems(
        capsuleId: String,
        lines: List<TodoLineDraft>,
        capsuleType: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {            val normalized = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
            if (normalized.isEmpty()) {
                return@withContext Result.failure(EmptyTodoItemsException())
            }
            if (normalized.any { lineTextContainsDisallowedNoteMediaRef(it.text) }) {
                return@withContext Result.failure(IllegalStateException("todo_mode_media_not_supported"))
            }
            if (!isKnownCapsuleType(capsuleType)) {
                return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
            }
            runCatching {
                transactionRunner.inTransaction {
                    val existing = capsuleDao.getById(capsuleId) ?: throw CapsuleNotFoundException(capsuleId)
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
                    val rows = capsuleDao.update(
                        existing.copy(
                            content = normalized.joinToString("\n") { it.text },
                            capsuleType = capsuleType,
                            updatedAt = now,
                            contentMode = ContentModeValues.TODO,
                        ),
                    )
                    if (rows == 0) throw CapsuleNotFoundException(capsuleId)
                    oldMedia
                }
            }.fold(
                onSuccess = { oldMedia ->
                    purgeOrphanLocalAttachmentFilesFullyRemoved(oldMedia)
                    Result.success(Unit)
                },
                onFailure = { Result.failure(it) },
            )
        }

    /**
     * 25 号注：旧模型遗留（世界 A 浮层 / 早期双轨），生产已无调用方或仅旧代码编译依赖；
     * 不要在新代码里调用，更不要经此写 `capsule_todo_items`（I2）。
     *
     * D-12 双轨保存编排：正文轨（任务行原文保留在 content，contentMode=NOTE）
     * 与待办轨（todo_items 全量替换）一次提交，供 Web 键盘直录（泡/编辑器）共用。
     * - id=null + content 非空：insertNew(content) → 替换 todo_items（保留正文）
     * - id!=null：updateExisting(content) → 同上（content 空白时跳过正文更新）
     * - content 空白且 todos 非空：退化为旧 todo 轨道（insertTodoCapsule）
     * - 两者皆空：失败（EmptyCapsuleContentException）
     */
    suspend fun upsertCapsuleWithTodos(
        id: String?,
        rawContent: String,
        todos: List<TodoLineDraft>,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val content = rawContent.trim()
        val normalizedTodos = todos.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        if (content.isEmpty() && normalizedTodos.isEmpty()) {
            return@withContext Result.failure(EmptyCapsuleContentException())
        }
        runCatching {
            val targetId: String = when {
                id != null -> {
                    if (content.isNotEmpty()) {
                        updateExisting(id, content, capsuleType).getOrElse { throw it }
                    }
                    id
                }
                content.isNotEmpty() ->
                    insertNew(content, capsuleType, inputMethod, source).getOrElse { throw it }
                else ->
                    insertTodoCapsule(normalizedTodos, capsuleType, inputMethod, source).getOrElse { throw it }
            }
            // 25 号 X2：待办行是正文的投影，随正文写入自动同步；todos 入参不再读取。
            targetId
        }
    }

    /**
     * 25 号注：旧模型遗留（世界 A 浮层 / 早期双轨），生产已无调用方或仅旧代码编译依赖；
     * 不要在新代码里调用，更不要经此写 `capsule_todo_items`（I2）。
     * 只替换 todo_items 行、不动正文——这正是 25 号要消除的「行与正文分叉」；
     * 桥的待办 RPC 已改为正文变换，本方法仅为编译兼容保留。
     */
    @Deprecated("25 号 I2：待办行只能由投影同步写；请用 transformContent + TaskLines 命令")
    suspend fun replaceTodoItemsKeepContent(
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
        runCatching {
            transactionRunner.inTransaction {
                val existing = capsuleDao.getById(capsuleId) ?: throw CapsuleNotFoundException(capsuleId)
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
                capsuleDao.update(existing.copy(updatedAt = now))
                Unit
            }
        }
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

    /**
     * 25 号注：旧模型遗留（世界 A 浮层 / 早期双轨），生产已无调用方或仅旧代码编译依赖；
     * 不要在新代码里调用，更不要经此写 `capsule_todo_items`（I2）。
     *
     * Converts a todo capsule to a plain note: merges todo lines into [FlashCapsuleEntity.content]
     * as plain text (no `[ ]` / `[x]` markers), sets [FlashCapsuleEntity.contentMode] to
     * [ContentModeValues.NOTE], deletes todo rows, and persists [newCapsuleType] (the color the user
     * picked when leaving 待办). Passing
     * [CapsuleTypeValues.ORANGE] is coerced to [CapsuleTypeValues.BLUE] so a note never stays on the
     * todo-only color while in note mode.
     */
    suspend fun convertTodoCapsuleToNote(
        capsuleId: String,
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
        // D-12 双轨：正文型胶囊（NOTE）保留原正文与类型 —— 待办删除只清任务行，
        // 不得把 content 覆盖成待办文本（旧逻辑会丢正文并强转 BLUE）。
        // 纯待办型胶囊（TODO）保持「任务行合并进正文 + 转 NOTE」的既有语义。
        val merged = if (existing.contentMode == ContentModeValues.NOTE && existing.content.isNotBlank()) {
            existing.content
        } else {
            todoItems.joinToString("\n") { it.content }.ifBlank { existing.content }
        }
        val finalType = if (existing.contentMode == ContentModeValues.NOTE &&
            isKnownCapsuleType(newCapsuleType) && newCapsuleType != CapsuleTypeValues.ORANGE
        ) {
            existing.capsuleType
        } else {
            persistedCapsuleType
        }
        val now = System.currentTimeMillis()
        val rows = capsuleDao.update(
            existing.copy(
                content = merged,
                capsuleType = finalType,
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

    // ── 全文搜索（α2：FTS 优先、LIKE 回落，接口隔离） ─────────────────────────────

    /**
     * 搜索活跃胶囊 id：FTS MATCH 优先；中文分词命中不足时回落 LIKE。
     * [ftsQuery] 已由调用方按 FTS 语法整形（裸词/前缀）；[likeQuery] 为原始子串。
     */
    fun searchActiveCapsuleIds(ftsQuery: String, likeQuery: String): List<String> {
        val ftsHits = runCatching { capsuleDao.searchCapsuleIdsByFts(ftsQuery) }.getOrDefault(emptyList())
        val activeIds = ftsHits.filter { id -> capsuleDao.getById(id)?.deletedAt == null }.toSet()
        if (activeIds.isNotEmpty()) return activeIds.toList()
        return capsuleDao.searchCapsuleIdsByLike(likeQuery)
            .filter { id -> capsuleDao.getById(id)?.deletedAt == null }
    }

    // ── 媒体写入的 AttachmentStore 适配（anzhuo：SHA-256 去重附件库） ─────────────

    /**
     * DB v24（anzhuo）：`MediaDraft → AttachmentStore → uri`。
     * 草稿 URI 指向 `attachments/` 之外的本地 `file://` 源时 stage 进附件库（去重）；
     * 其余（已 stage 的附件 URI、content:// 等）原样保留。
     */
    private suspend fun resolveMediaDrafts(items: List<MediaDraft>): List<MediaDraft> =
        items.map { draft -> resolveMediaDraft(draft) }

    private suspend fun resolveMediaDraft(draft: MediaDraft): MediaDraft {
        val source = localSourceFileOutsideAttachments(draft.uri) ?: return draft
        val staged = attachmentStore.stage(source.inputStream(), draft.mimeType).getOrNull()
            ?: return draft
        // 统一存绝对路径（不用 file:/// URI），避免同一文件多拼写导致 GC 误判
        val canonicalUri = File(appFilesDir, staged.relativePath).canonicalFile.absolutePath
        return draft.copy(
            uri = canonicalUri,
            mimeType = staged.mimeType,
            sizeBytes = draft.sizeBytes ?: staged.sizeBytes,
        )
    }

    private fun localSourceFileOutsideAttachments(uriString: String): File? {
        val u = uriString.trim()
        if (u.isEmpty()) return null
        val parsed = try {
            URI(u)
        } catch (_: Exception) {
            return null
        }
        if (parsed.scheme != "file") return null
        val path = parsed.path ?: return null
        val target = try {
            File(path).canonicalFile
        } catch (_: Exception) {
            return null
        }
        if (!target.isFile) return null
        val attachmentsRoot = try {
            File(appFilesDir, "attachments").canonicalFile
        } catch (_: Exception) {
            return null
        }
        val rootPath = attachmentsRoot.path
        val targetPath = target.path
        if (targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)) return null
        return target
    }

    private fun replaceMediaItemsInternal(
        capsuleId: String,
        items: List<MediaDraft>,
        now: Long,
    ): ReplaceMediaResult {
        val oldRows = mediaItemDao.listByCapsuleIdSync(capsuleId)
        val normalized = normalizeMediaDrafts(items)
        val newUriSet = normalized.map { it.uri }.toSet()
        mediaItemDao.deleteByCapsuleId(capsuleId)
        if (normalized.isEmpty()) {
            return ReplaceMediaResult(emptyList(), oldRows, newUriSet)
        }
        val inserted =
            mediaItemDao.insertAll(
                normalized.map { draft ->
                    CapsuleMediaItemEntity(
                        capsuleId = capsuleId,
                        uri = draft.uri,
                        mimeType = draft.mimeType,
                        width = draft.width,
                        height = draft.height,
                        sizeBytes = draft.sizeBytes,
                        sortOrder = draft.sortOrder,
                        createdAt = now,
                        updatedAt = now,
                    )
                },
            )
        val persisted =
            normalized.zip(inserted).map { (draft, mid) ->
                PersistedMediaRef(draft = draft, mediaId = mid)
            }
        return ReplaceMediaResult(persisted, oldRows, newUriSet)
    }

    private fun runPostReplaceMediaGc(result: ReplaceMediaResult) {
        purgeOrphanLocalAttachmentFilesAfterReplace(result.gcOldRows, result.gcNewUriSet)
    }

    private fun purgeOrphanLocalAttachmentFilesAfterReplace(
        oldRows: List<CapsuleMediaItemEntity>,
        newUriSet: Set<String>,
    ) {
        val candidates = oldRows.map { it.uri }.distinct().filter { it !in newUriSet }
        for (uri in candidates) {
            deleteAppLocalAttachmentFileIfUnreferenced(uri)
        }
    }

    private fun purgeOrphanLocalAttachmentFilesFullyRemoved(removedRows: List<CapsuleMediaItemEntity>) {
        for (uri in removedRows.map { it.uri }.distinct()) {
            deleteAppLocalAttachmentFileIfUnreferenced(uri)
        }
    }

    /**
     * 附件文件判活键：`/media/<name>`、绝对路径、`file:///…` 三种拼写统一归一为
     * attachments 目录下的文件名（SHA-256 命名全局唯一）。
     * 历史 bug：GC 按原始 URI 字符串做 countByUri，编辑器自动保存把行 uri 从
     * `file:///…` 重写成绝对路径后旧拼写计数为 0 → 仍被引用的文件被误删。
     */
    private fun attachmentFileName(filesDir: File, uri: String): String? {
        val u = uri.trim()
        if (u.isEmpty()) return null
        if (u.startsWith("/media/")) {
            return runCatching { java.net.URLDecoder.decode(u.removePrefix("/media/"), "UTF-8") }
                .getOrNull()?.substringAfterLast('/')
        }
        relativeAttachmentPathFromStoredUriForCapsule(filesDir, u)?.let { return it.substringAfterLast('/') }
        if (u.startsWith("/")) {
            val attachmentsRoot = File(filesDir, "attachments").canonicalFile
            val f = runCatching { File(u).canonicalFile }.getOrNull() ?: return null
            if (f.path == attachmentsRoot.path || f.path.startsWith(attachmentsRoot.path + File.separator)) {
                return f.name
            }
        }
        return null
    }

    private fun deleteAppLocalAttachmentFileIfUnreferenced(uriString: String) {
        if (!shouldAutoCleanupImages()) return
        val key = attachmentFileName(appFilesDir, uriString) ?: return
        val file = File(File(appFilesDir, "attachments"), key)
        if (!file.isFile) return
        // ① 任意拼写的媒体行引用都算活着（countByUri 的字符串相等不够）
        val mediaStillRefs = runCatching { mediaItemDao.listAllUrisSync() }.getOrDefault(emptyList())
            .any { attachmentFileName(appFilesDir, it) == key }
        if (mediaStillRefs) return
        // ② 正文 markdown 内联引用（![](/media/<key>)）也算活着；含回收站胶囊（恢复后须可用）
        if (runCatching { capsuleDao.countContentRef(key) }.getOrDefault(0) > 0) return
        runCatching { file.delete() }
    }
}

private fun FlashCapsuleEntity.toDomain(): FlashCapsule =
    FlashCapsule(
        id = id,
        content = content,
        capsuleType = capsuleType,
        inputMethod = inputMethod,
        triggerSource = triggerSource,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        contentMode = contentMode,
        voiceRecordingPath = voiceRecordingPath,
        isPinned = isPinned,
        isFavorite = isFavorite,
        tags = tags,
        attributionSource = attributionSource,
        relatedCapsuleId = relatedCapsuleId,
        extensions = extensions,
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

private data class PersistedMediaRef(
    val draft: MediaDraft,
    val mediaId: Long,
)

private data class ReplaceMediaResult(
    val persisted: List<PersistedMediaRef>,
    val gcOldRows: List<CapsuleMediaItemEntity>,
    val gcNewUriSet: Set<String>,
)

private fun normalizeMediaDrafts(items: List<MediaDraft>): List<MediaDraft> =
    items.mapNotNull { item ->
        val uri = item.uri.trim()
        if (uri.isEmpty()) null
        else item.copy(uri = uri)
    }.mapIndexed { index, item ->
        item.copy(sortOrder = index)
    }

private fun lineTextContainsDisallowedNoteMediaRef(text: String): Boolean =
    MARKDOWN_MEDIA_REF_REGEX.containsMatchIn(text) || WIKILINK_ATTACHMENT_REF_REGEX.containsMatchIn(text)

private val MARKDOWN_MEDIA_REF_REGEX = Regex("!\\[[^\\]]*\\]\\(minddump-media://([^\\)]+)\\)")
private val WIKILINK_ATTACHMENT_REF_REGEX = Regex("!\\[\\[(attachments/[^\\]]+)\\]\\]")

private fun relativeAttachmentPathFromStoredUriForCapsule(filesDir: File, uriString: String): String? {
    val u = uriString.trim()
    if (u.isEmpty()) return null
    val parsed = try {
        URI(u)
    } catch (_: Exception) {
        return null
    }
    if (parsed.scheme != "file") return null
    val path = parsed.path ?: return null
    val base = filesDir.canonicalFile
    val attachmentsRoot = File(base, "attachments").canonicalFile
    val target = File(path).canonicalFile
    val rootPath = attachmentsRoot.path
    val targetPath = target.path
    if (targetPath != rootPath && !targetPath.startsWith(rootPath + File.separator)) return null
    return base.toPath().relativize(target.toPath()).toString().replace(File.separatorChar, '/')
}

private fun localAttachmentFileUnderAppFilesDir(filesDir: File, uriString: String): File? {
    val rel = relativeAttachmentPathFromStoredUriForCapsule(filesDir, uriString) ?: return null
    val base = filesDir.canonicalFile
    val target = File(filesDir, rel).canonicalFile
    val basePath = base.path
    val targetPath = target.path
    if (targetPath != basePath && !targetPath.startsWith(basePath + File.separator)) return null
    return target.takeIf { it.isFile }
}

private fun CapsuleMediaItemEntity.toDomain(): CapsuleMediaItem = CapsuleMediaItem(
    id = id,
    capsuleId = capsuleId,
    uri = uri,
    mimeType = mimeType,
    width = width,
    height = height,
    sizeBytes = sizeBytes,
    sortOrder = sortOrder,
    extensions = extensions,
)
