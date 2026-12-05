package com.minddump.core.data

import com.minddump.core.data.local.CapsuleDateCountRow
import com.minddump.core.data.local.CapsuleListItemRow
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleFirstMediaRow
import com.minddump.core.data.local.CapsuleActiveMediaRow
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.RecentFeedRow
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.TodoFeedRow
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TodoProgressRow
import com.minddump.core.data.local.TriggerSourceValues
import com.minddump.core.data.todo.TaskLines
import com.minddump.core.data.todo.TodoCapsuleNotOrangeException
import com.minddump.core.data.todo.TodoIndexException
import com.minddump.core.data.todo.TodoTextMismatchException
import com.minddump.core.data.media.AttachmentStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// ---------------------------------------------------------------
// Unit tests for the DB v24 CapsuleRepository (main-repo parity).
//
// Plain JVM tests: Room transactions are not exercised here (no Android
// env); the transaction runner passes through. Transaction paths are
// covered by instrumented tests.
// ---------------------------------------------------------------

private class FakeFlashCapsuleDao : FlashCapsuleDao {
    val entities = ConcurrentHashMap<String, FlashCapsuleEntity>()

    override fun countContentRef(attachmentName: String): Int =
        entities.values.count { it.content.contains(attachmentName) }

    override fun insert(entity: FlashCapsuleEntity): Long {
        entities[entity.id] = entity
        return 1L
    }

    override fun update(entity: FlashCapsuleEntity): Int =
        if (entities.containsKey(entity.id)) {
            entities[entity.id] = entity
            1
        } else {
            0
        }

    override fun getById(id: String): FlashCapsuleEntity? = entities[id]

    override fun listAllSync(): List<FlashCapsuleEntity> = entities.values.toList()

    override fun observeActiveDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(
            entities.values
                .filter { it.deletedAt == null }
                .sortedWith(compareByDescending<FlashCapsuleEntity> { it.isPinned }.thenByDescending { it.updatedAt }),
        )

    override fun observeActiveFavoritesDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt == null && it.isFavorite }.sortedByDescending { it.updatedAt })

    override fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt != null }.sortedByDescending { it.deletedAt })

    override fun restore(id: String, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        if (e.deletedAt == null) return 0
        entities[id] = e.copy(deletedAt = null, updatedAt = updatedAt)
        return 1
    }

    override fun purgeSoftDeletedBefore(cutoffMillis: Long): Int {
        val ids = entities.values.filter { it.deletedAt != null && it.deletedAt < cutoffMillis }.map { it.id }
        ids.forEach { entities.remove(it) }
        return ids.size
    }

    override fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<String> =
        entities.values.filter { it.deletedAt != null && it.deletedAt < cutoffMillis }.map { it.id }

    override fun softDelete(id: String, deletedAt: Long, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        if (e.deletedAt != null) return 0
        entities[id] = e.copy(deletedAt = deletedAt, updatedAt = updatedAt)
        return 1
    }

    override fun deleteById(id: String): Int = if (entities.remove(id) != null) 1 else 0

    override fun updateVoiceRecordingPath(id: String, path: String?, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(voiceRecordingPath = path, updatedAt = updatedAt)
        return 1
    }

    override suspend fun listAllVoiceRecordingPaths(): List<String> =
        entities.values.mapNotNull { it.voiceRecordingPath }

    override fun updateInputMethod(id: String, inputMethod: String, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(inputMethod = inputMethod, updatedAt = updatedAt)
        return 1
    }

    override fun setPinned(id: String, pinned: Boolean, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(isPinned = pinned, updatedAt = updatedAt)
        return 1
    }

    override fun setFavorite(id: String, favorite: Boolean, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(isFavorite = favorite, updatedAt = updatedAt)
        return 1
    }

    override fun updateAttributionSource(id: String, source: String?): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(attributionSource = source)
        return 1
    }

    override fun observeActiveDateCounts(): Flow<List<CapsuleDateCountRow>> =
        flowOf(
            entities.values
                .filter { it.deletedAt == null }
                .groupBy { it.createdAt / 86_400_000L }
                .map { (_, group) -> CapsuleDateCountRow(date = group.first().createdAt.toString(), count = group.size) },
        )

    override fun observeDeletedDateCounts(): Flow<List<CapsuleDateCountRow>> = flowOf(emptyList())

    override fun listActiveItemsByDate(
        dayStartMillis: Long,
        dayEndMillis: Long,
        limit: Int,
        offset: Int,
    ): List<CapsuleListItemRow> = emptyList()

    override fun listDeletedItemsByDate(
        dayStartMillis: Long,
        dayEndMillis: Long,
        limit: Int,
        offset: Int,
    ): List<CapsuleListItemRow> = emptyList()

    /** FTS 在单测 fake 中模拟为不命中（驱动 LIKE 回落路径）。 */
    override fun searchCapsuleIdsByFts(query: String): List<String> = emptyList()

    override fun searchCapsuleIdsByLike(rawQuery: String): List<String> =
        entities.values.filter { it.content.contains(rawQuery) }.map { it.id }
}

private class FakeTodoItemDao : TodoItemDao {
    val items = LinkedHashMap<Long, TodoItemEntity>()
    private var nextId = 1L

    override fun insertAll(items: List<TodoItemEntity>) {
        for (item in items) {
            val id = nextId++
            this.items[id] = item.copy(id = id)
        }
    }

    override fun observeByCapsuleId(capsuleId: String): Flow<List<TodoItemEntity>> =
        flowOf(items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder })

    override fun listByCapsuleIdSync(capsuleId: String): List<TodoItemEntity> =
        items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun observeTodoItemsForActiveTodoCapsules(): Flow<List<TodoItemEntity>> =
        flowOf(items.values.sortedWith(compareBy<TodoItemEntity> { it.capsuleId }.thenBy { it.sortOrder }))

    override fun observeTodoFeedForSidebar(): Flow<List<TodoFeedRow>> = flowOf(emptyList())

    override fun observeRecentFeedForSidebar(): Flow<List<RecentFeedRow>> = flowOf(emptyList())

    override fun updateRow(item: TodoItemEntity): Int {
        if (!items.containsKey(item.id)) return 0
        items[item.id] = item
        return 1
    }

    override fun deleteById(id: Long): Int = if (items.remove(id) != null) 1 else 0

    override fun countByCapsuleId(capsuleId: String): Int =
        items.values.count { it.capsuleId == capsuleId }

    override fun countDoneByCapsuleId(capsuleId: String): Int =
        items.values.count { it.capsuleId == capsuleId && it.isDone }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = items.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { items.remove(it) }
        return ids.size
    }

    override fun observeTodoProgressAll(): Flow<List<TodoProgressRow>> =
        flowOf(
            items.values
                .groupBy { it.capsuleId }
                .map { (capsuleId, group) ->
                    TodoProgressRow(
                        capsuleId = capsuleId,
                        totalCount = group.size,
                        completedCount = group.count { it.isDone },
                    )
                },
        )
}

private class FakeCapsuleMediaItemDao : CapsuleMediaItemDao {
    val items = LinkedHashMap<Long, CapsuleMediaItemEntity>()
    private var nextId = 1L

    override fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleMediaItemEntity>> =
        flowOf(items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder })

    override fun listByCapsuleIdSync(capsuleId: String): List<CapsuleMediaItemEntity> =
        items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun getById(id: Long): CapsuleMediaItemEntity? = items[id]

    override fun countByUri(uri: String): Int = items.values.count { it.uri == uri }

    override fun listAllUrisSync(): List<String> = items.values.map { it.uri }

    override fun insertAll(items: List<CapsuleMediaItemEntity>): List<Long> =
        items.map { item ->
            val id = nextId++
            this.items[id] = item.copy(id = id)
            id
        }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = items.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { items.remove(it) }
        return ids.size
    }

    override fun deleteById(id: Long): Int = if (items.remove(id) != null) 1 else 0

    override fun updateExtensions(id: Long, extensions: String?, now: Long): Int {
        val current = items[id] ?: return 0
        items[id] = current.copy(extensions = extensions, updatedAt = now)
        return 1
    }

    override fun observeFirstMediaForActiveCapsules(): Flow<List<CapsuleFirstMediaRow>> = flowOf(emptyList())

    override fun observeMediaForActiveCapsules(): Flow<List<CapsuleActiveMediaRow>> = flowOf(emptyList())

    override fun observeAllMediaForActiveCapsules(): Flow<List<CapsuleMediaItemEntity>> = flowOf(emptyList())
}

class CapsuleRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val capsuleDao = FakeFlashCapsuleDao()
    private val todoDao = FakeTodoItemDao()
    private val mediaDao = FakeCapsuleMediaItemDao()

    private fun repo(autoCleanup: Boolean = true): CapsuleRepository =
        CapsuleRepository(
            capsuleDao = capsuleDao,
            todoItemDao = todoDao,
            mediaItemDao = mediaDao,
            attachmentStore = AttachmentStore(appFilesDir = tmp.root),
            appFilesDir = tmp.root,
            shouldAutoCleanupImages = { autoCleanup },
            // Room 事务不在纯 JVM 单测覆盖（无 Android 环境）；事务路径留给仪器测试
            transactionRunner = DbTransactionRunner.passthrough(),
        )

    // ── insertNew ────────────────────────────────────────────────────────────

    @Test
    fun insertNewRejectsBlankContent() = runTest {
        val result = repo().insertNew("   ", CapsuleTypeValues.RED, InputMethodValues.VOICE, "tile")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyCapsuleContentException)
    }

    @Test
    fun insertNewRejectsUnknownCapsuleType() = runTest {
        val result = repo().insertNew("hi", "FLASH", InputMethodValues.VOICE, "tile")
        assertTrue(result.isFailure)
    }

    @Test
    fun insertNewPersistsNoteWithColorType() = runTest {
        val result = repo().insertNew("hello", CapsuleTypeValues.RED, InputMethodValues.VOICE, "tile")
        assertTrue(result.isSuccess)
        val entity = capsuleDao.entities[result.getOrThrow()]
        assertNotNull(entity)
        assertEquals(ContentModeValues.NOTE, entity!!.contentMode)
        assertEquals(CapsuleTypeValues.RED, entity.capsuleType)
    }

    // ── insertTodoCapsule ────────────────────────────────────────────────────

    @Test
    fun insertTodoCapsuleCreatesTodoRows() = runTest {
        val lines = listOf(TodoLineDraft("buy milk", false), TodoLineDraft("walk dog", true))
        val result = repo().insertTodoCapsule(lines, CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "overlay")
        assertTrue(result.isSuccess)
        val capsuleId = result.getOrThrow()
        assertEquals(ContentModeValues.TODO, capsuleDao.entities[capsuleId]!!.contentMode)
        val todos = todoDao.listByCapsuleIdSync(capsuleId)
        assertEquals(2, todos.size)
        assertEquals("buy milk", todos[0].content)
        assertTrue(todos[1].isDone)
        assertNotNull(todos[1].doneAt)
    }

    @Test
    fun insertTodoCapsuleRejectsAllBlankLines() = runTest {
        val result = repo().insertTodoCapsule(
            listOf(TodoLineDraft("  ", false)),
            CapsuleTypeValues.ORANGE,
            InputMethodValues.MANUAL,
            "overlay",
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyTodoItemsException)
    }

    // ── isTodoModeCapsule（v4 增补 Q25/T6：待办卡「截图」补图先判，D9 拒收） ──

    @Test
    fun isTodoModeCapsuleTrueForLegacyTodoCapsule() = runTest {
        val id = repo().insertTodoCapsule(
            listOf(TodoLineDraft("buy milk", false)),
            CapsuleTypeValues.ORANGE,
            InputMethodValues.MANUAL,
            "overlay",
        ).getOrThrow()
        assertTrue(repo().isTodoModeCapsule(id))
    }

    @Test
    fun isTodoModeCapsuleFalseForNoteAndMissing() = runTest {
        val r = repo()
        val noteId = r.insertNew("hello", CapsuleTypeValues.RED, InputMethodValues.MANUAL, "tile").getOrThrow()
        assertFalse(r.isTodoModeCapsule(noteId))
        assertFalse(r.isTodoModeCapsule("missing-id"))
    }

    // ── upsertDraft / updateExisting ─────────────────────────────────────────

    @Test
    fun upsertDraftInsertsThenUpdatesAndBlankIsNoOp() = runTest {
        val repository = repo()
        val id = repository.upsertDraft(null, "draft", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "overlay")
            .getOrThrow()!!
        assertEquals("draft", capsuleDao.entities[id]!!.content)

        val noop = repository.upsertDraft(id, "  ", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "overlay")
        assertTrue(noop.isSuccess)
        assertEquals("draft", capsuleDao.entities[id]!!.content)

        repository.upsertDraft(id, "updated", CapsuleTypeValues.YELLOW, InputMethodValues.MANUAL, "overlay")
        assertEquals("updated", capsuleDao.entities[id]!!.content)
        assertEquals(CapsuleTypeValues.YELLOW, capsuleDao.entities[id]!!.capsuleType)
    }

    @Test
    fun updateExistingRejectsBlankContent() = runTest {
        val repository = repo()
        val id = repository.insertNew("note", CapsuleTypeValues.BLUE, InputMethodValues.VOICE, "tile").getOrThrow()
        val result = repository.updateExisting(id, " ", CapsuleTypeValues.BLUE)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyCapsuleContentException)
    }

    // ── soft delete / restore / purge ────────────────────────────────────────

    @Test
    fun softDeleteThenRestoreRoundTrip() = runTest {
        val repository = repo()
        val id = repository.insertNew("temp", CapsuleTypeValues.GREEN, InputMethodValues.VOICE, "tile").getOrThrow()
        assertTrue(repository.softDeleteById(id).isSuccess)
        assertNotNull(capsuleDao.entities[id]!!.deletedAt)
        // double delete fails (already deleted)
        assertTrue(repository.softDeleteById(id).isFailure)
        assertTrue(repository.restoreById(id).isSuccess)
        assertNull(capsuleDao.entities[id]!!.deletedAt)
        // restore on active capsule fails
        assertTrue(repository.restoreById(id).isFailure)
    }

    // ── toggles ──────────────────────────────────────────────────────────────

    @Test
    fun togglePinnedAndFavorite() = runTest {
        val repository = repo()
        val id = repository.insertNew("n", CapsuleTypeValues.BLUE, InputMethodValues.VOICE, "tile").getOrThrow()
        assertTrue(repository.togglePinned(id).isSuccess)
        assertTrue(capsuleDao.entities[id]!!.isPinned)
        assertTrue(repository.togglePinned(id).isSuccess)
        assertFalse(capsuleDao.entities[id]!!.isPinned)
        assertTrue(repository.toggleFavorite(id).isSuccess)
        assertTrue(capsuleDao.entities[id]!!.isFavorite)
    }

    @Test
    fun togglesFailForMissingCapsule() = runTest {
        val repository = repo()
        assertTrue(repository.togglePinned("missing").isFailure)
        assertTrue(repository.toggleFavorite("missing").isFailure)
    }

    // ── updateVoiceRecordingPath / updateAttributionSource ───────────────────

    @Test
    fun updateVoiceRecordingPathAndAttribution() = runTest {
        val repository = repo()
        val id = repository.insertNew("n", CapsuleTypeValues.BLUE, InputMethodValues.VOICE, "tile").getOrThrow()
        assertTrue(repository.updateVoiceRecordingPath(id, "/tmp/a.wav").isSuccess)
        assertEquals("/tmp/a.wav", capsuleDao.entities[id]!!.voiceRecordingPath)
        assertTrue(repository.updateAttributionSource(id, "  source:  x  ").isSuccess)
        assertEquals("source:  x", capsuleDao.entities[id]!!.attributionSource)
        assertTrue(repository.updateAttributionSource(id, "   ").isSuccess)
        assertNull(capsuleDao.entities[id]!!.attributionSource)
    }

    // ── convertTodoCapsuleToNote ─────────────────────────────────────────────

    @Test
    fun convertTodoCapsuleToNoteMergesLinesAndCoercesOrangeToBlue() = runTest {
        val repository = repo()
        val id = repository.insertTodoCapsule(
            listOf(TodoLineDraft("task a", false), TodoLineDraft("task b", false)),
            CapsuleTypeValues.ORANGE,
            InputMethodValues.MANUAL,
            "overlay",
        ).getOrThrow()

        val result = repository.convertTodoCapsuleToNote(id, CapsuleTypeValues.ORANGE)
        assertTrue(result.isSuccess)
        val entity = capsuleDao.entities[id]!!
        assertEquals(ContentModeValues.NOTE, entity.contentMode)
        assertEquals(CapsuleTypeValues.BLUE, entity.capsuleType)
        assertEquals("task a\ntask b", entity.content)
        assertEquals(0, todoDao.countByCapsuleId(id))
    }

    @Test
    fun convertTodoCapsuleToNoteRejectsAllFilterValue() = runTest {
        val repository = repo()
        val id = repository.insertTodoCapsule(
            listOf(TodoLineDraft("t", false)),
            CapsuleTypeValues.ORANGE,
            InputMethodValues.MANUAL,
            "overlay",
        ).getOrThrow()
        val result = repository.convertTodoCapsuleToNote(id, CapsuleTypeValues.ALL)
        assertTrue(result.isFailure)
    }

    // ── appendMediaItems（AttachmentStore 适配：SHA-256 去重落库） ─────────────

    @Test
    fun appendMediaItemsStagesExternalFileThroughAttachmentStore() = runTest {
        val repository = repo()
        val capsuleId = repository.insertNew("with media", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "tile")
            .getOrThrow()

        // 源文件在 attachments/ 之外 → 应被 stage 成 SHA-256 去重附件
        val src = tmp.newFile("src.png")
        src.writeBytes(byteArrayOf(1, 2, 3, 4))

        // 已 stage 的附件（attachments/ 内）→ 原样保留
        val attachmentsDir = File(tmp.root, "attachments").apply { mkdirs() }
        val already = File(attachmentsDir, "already.jpg")
        already.writeBytes(byteArrayOf(9, 9))

        val result = repository.appendMediaItems(
            capsuleId,
            listOf(
                MediaDraft(uri = src.toURI().toString(), mimeType = "image/png"),
                MediaDraft(uri = already.toURI().toString(), mimeType = "image/jpeg"),
            ),
        )
        assertTrue(result.isSuccess)

        val rows = mediaDao.listByCapsuleIdSync(capsuleId)
        assertEquals(2, rows.size)
        val stagedRow = rows.first { it.mimeType == "image/png" }
        // 统一存绝对路径（不再用 file:/// URI）
        val attachmentsRoot = File(tmp.root, "attachments").canonicalFile
        assertTrue(stagedRow.uri.startsWith(attachmentsRoot.absolutePath))
        assertTrue(File(stagedRow.uri).isFile)
        assertEquals(4L, stagedRow.sizeBytes)
        // SHA-256 文件名：64 hex 字符 + ".png"
        val name = File(stagedRow.uri).name
        assertTrue(name.endsWith(".png"))
        assertEquals(64 + 4, name.length)

        val keptRow = rows.first { it.mimeType == "image/jpeg" }
        assertEquals(already.toURI().toString(), keptRow.uri)
    }

    // ── setScreenshotCaption（27 号 Q20 回归：图注与图片必须上屏到正文） ──────

    private var screenshotSeq = 0

    /** 复刻侧边栏 ✂ 写路径：截图随手记（正文=回退文案）+ 附件库 stage 的 PNG。 */
    private suspend fun saveScreenshotCapsule(repository: CapsuleRepository): Pair<String, Long> {
        val src = tmp.newFile("sidebar-shot-${++screenshotSeq}.png")
        src.writeBytes(byteArrayOf(1, 2, 3, 4))
        val outcome = repository.saveCapsule(
            CapsuleSaveDraft(
                id = null,
                content = "屏幕截图",
                capsuleType = CapsuleTypeValues.BLUE,
                inputMethod = InputMethodValues.MANUAL,
                source = TriggerSourceValues.SIDEBAR_SCREENSHOT,
                mediaItems = listOf(MediaDraft(uri = src.toURI().toString(), mimeType = "image/png")),
            ),
        )
        val capsule = (outcome.getOrThrow() as CapsuleSaveOutcome.Saved).capsule
        val mediaId = mediaDao.listByCapsuleIdSync(capsule.id).last().id
        return capsule.id to mediaId
    }

    @Test
    fun setScreenshotCaption_syncsContentForScreenshotCapsule() = runTest {
        val repository = repo()
        val (capsuleId, mediaId) = saveScreenshotCapsule(repository)

        // 截图落库即同步正文（caption = null → 回退文案 + 内联图片）：详情页要有图
        repository.setScreenshotCaption(capsuleId, mediaId, caption = null, fallbackText = "屏幕截图")
            .getOrThrow()
        val stagedName = File(mediaDao.getById(mediaId)!!.uri).name
        assertEquals(
            "屏幕截图\n\n![](/media/$stagedName)",
            capsuleDao.entities[capsuleId]!!.content,
        )
        // 无图注时 extensions caption 键不落值（MediaCaptionJson.remove(null) = null）
        assertNull(mediaDao.getById(mediaId)!!.extensions)

        // 用户输入图注 ✓ → 正文与 extensions 同步改写，图片行保留
        repository.setScreenshotCaption(capsuleId, mediaId, caption = "会议白板", fallbackText = "屏幕截图")
            .getOrThrow()
        assertEquals("会议白板\n\n![](/media/$stagedName)", capsuleDao.entities[capsuleId]!!.content)
        assertTrue(mediaDao.getById(mediaId)!!.extensions!!.contains("\"caption\":\"会议白板\""))
    }

    @Test
    fun setScreenshotCaption_blankCaptionFallsBackToPreviewText() = runTest {
        val repository = repo()
        val (capsuleId, mediaId) = saveScreenshotCapsule(repository)
        repository.setScreenshotCaption(capsuleId, mediaId, caption = "一稿", fallbackText = "屏幕截图")
            .getOrThrow()

        // 清空图注 = 删键 + 正文回退文案（药丸/标题同步回退）
        repository.setScreenshotCaption(capsuleId, mediaId, caption = "   ", fallbackText = "屏幕截图")
            .getOrThrow()
        val stagedName = File(mediaDao.getById(mediaId)!!.uri).name
        assertEquals("屏幕截图\n\n![](/media/$stagedName)", capsuleDao.entities[capsuleId]!!.content)
        assertNull(mediaDao.getById(mediaId)!!.extensions)
    }

    @Test
    fun setScreenshotCaption_keepsContentForNonScreenshotCapsule() = runTest {
        val repository = repo()
        val capsuleId = repository.insertNew("正文别动", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "tile")
            .getOrThrow()
        val file = File(File(tmp.root, "attachments").apply { mkdirs() }, "kept.jpg")
        file.writeBytes(byteArrayOf(9, 9))
        assertTrue(
            repository.appendMediaItems(
                capsuleId,
                listOf(MediaDraft(uri = file.toURI().toString(), mimeType = "image/jpeg")),
            ).isSuccess,
        )
        val mediaId = mediaDao.listByCapsuleIdSync(capsuleId).last().id

        // 非截图随手记（截图存入已有胶囊等）：只写附件 extensions，正文不动
        repository.setScreenshotCaption(capsuleId, mediaId, caption = "附件说明", fallbackText = "屏幕截图")
            .getOrThrow()
        assertEquals("正文别动", capsuleDao.entities[capsuleId]!!.content)
        assertTrue(mediaDao.getById(mediaId)!!.extensions!!.contains("\"caption\":\"附件说明\""))
    }

    // ── 附件 GC 判活（回归：清理误删仍被引用的图片）────────────────────────────

    @Test
    fun gcKeepsFileWhenNewRowUsesDifferentUriSpelling() = runTest {
        val repository = repo()
        val capsuleId = repository.insertNew("m", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        val attachmentsDir = File(tmp.root, "attachments").apply { mkdirs() }
        val file = File(attachmentsDir, "abc.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        // 旧行：file:/// 拼写
        assertTrue(
            repository.appendMediaItems(
                capsuleId,
                listOf(MediaDraft(uri = file.toURI().toString(), mimeType = "image/png")),
            ).isSuccess,
        )
        // 新行：同一文件改用 /media/ 同源拼写（编辑器快照回传）
        assertTrue(
            repository.replaceMediaItems(
                capsuleId,
                listOf(MediaDraft(uri = "/media/abc.png", mimeType = "image/png")),
            ).isSuccess,
        )
        assertTrue("同一附件文件的不同 URI 拼写不得被 GC 误删", file.isFile)
    }

    @Test
    fun gcKeepsFileReferencedFromCapsuleContent() = runTest {
        val repository = repo()
        val attachmentsDir = File(tmp.root, "attachments").apply { mkdirs() }
        val file = File(attachmentsDir, "body.png").apply { writeBytes(byteArrayOf(7, 8)) }
        val capsuleId = repository.insertNew(
            "正文内联图片\n\n![](/media/body.png)",
            CapsuleTypeValues.BLUE,
            InputMethodValues.MANUAL,
            "web",
        ).getOrThrow()
        assertTrue(
            repository.appendMediaItems(
                capsuleId,
                listOf(MediaDraft(uri = file.absolutePath, mimeType = "image/png")),
            ).isSuccess,
        )
        // 删掉媒体行 → GC 候选；但正文仍在引用该文件 → 必须保留
        assertTrue(repository.replaceMediaItems(capsuleId, emptyList()).isSuccess)
        assertTrue("正文 markdown 引用中的附件不得被 GC 删除", file.isFile)
    }

    @Test
    fun gcDeletesFileWithNoRemainingReference() = runTest {
        val repository = repo()
        val capsuleId = repository.insertNew("no ref", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        val attachmentsDir = File(tmp.root, "attachments").apply { mkdirs() }
        val file = File(attachmentsDir, "orphan.png").apply { writeBytes(byteArrayOf(5)) }
        assertTrue(
            repository.appendMediaItems(
                capsuleId,
                listOf(MediaDraft(uri = file.absolutePath, mimeType = "image/png")),
            ).isSuccess,
        )
        assertTrue(repository.replaceMediaItems(capsuleId, emptyList()).isSuccess)
        assertFalse("无任何引用的附件应被清理", file.isFile)
    }

    @Test
    fun appendMediaItemsRejectsTodoModeCapsule() = runTest {
        val repository = repo()
        val capsuleId = repository.insertTodoCapsule(
            listOf(TodoLineDraft("t", false)),
            CapsuleTypeValues.ORANGE,
            InputMethodValues.MANUAL,
            "overlay",
        ).getOrThrow()
        val result = repository.appendMediaItems(
            capsuleId,
            listOf(MediaDraft(uri = "file:///x.png", mimeType = "image/png")),
        )
        assertTrue(result.isFailure)
    }

    // ── todo progress ────────────────────────────────────────────────────────

    @Test
    fun observeTodoProgressAllAggregatesByCapsule() = runTest {
        todoDao.insertAll(
            listOf(
                TodoItemEntity(
                    capsuleId = "c1", content = "a", sortOrder = 0, isDone = true,
                    doneAt = 1L, createdAt = 1L, updatedAt = 1L,
                ),
                TodoItemEntity(
                    capsuleId = "c1", content = "b", sortOrder = 1, isDone = false,
                    doneAt = null, createdAt = 1L, updatedAt = 1L,
                ),
                TodoItemEntity(
                    capsuleId = "c2", content = "c", sortOrder = 0, isDone = true,
                    doneAt = 1L, createdAt = 1L, updatedAt = 1L,
                ),
            ),
        )
        val map = repo().observeTodoProgressAll().first()
        assertEquals(2 to 1, map["c1"]!!.let { it.totalCount to it.completedCount })
        assertEquals(1 to 1, map["c2"]!!.let { it.totalCount to it.completedCount })
    }

    // ── searchActiveCapsuleIds（FTS 优先、LIKE 回落） ──────────────────────────

    @Test
    fun searchFallsBackToLikeAndFiltersDeleted() = runTest {
        val repository = repo()
        val active = repository.insertNew("kernel panic fix", CapsuleTypeValues.BLUE, InputMethodValues.VOICE, "tile")
            .getOrThrow()
        val deleted = repository.insertNew("kernel module", CapsuleTypeValues.BLUE, InputMethodValues.VOICE, "tile")
            .getOrThrow()
        repository.softDeleteById(deleted)

        // fake FTS 永不命中 → LIKE 回落；软删胶囊被过滤
        val ids = repository.searchActiveCapsuleIds(ftsQuery = "kernel", likeQuery = "kernel")
        assertEquals(listOf(active), ids)
    }

    // ── upsertCapsuleWithTodos（D-12 双轨保存编排） ────────────────────────────

    @Test
    fun upsertNewWithContentAndTodosPersistsBothTracks() = runTest {
        val repository = repo()
        val content = "周五采购\n- [ ] 买3个鸡蛋"
        val todos = listOf(TodoLineDraft(text = "买3个鸡蛋", isDone = false))

        val id = repository.upsertCapsuleWithTodos(
            id = null,
            rawContent = content,
            todos = todos,
            capsuleType = CapsuleTypeValues.ORANGE,
            inputMethod = InputMethodValues.MANUAL,
            source = "web",
        ).getOrThrow()

        // 正文轨：任务行原文保留在 content（CC-2/D-12 语义）
        val capsule = repository.getById(id)!!
        assertTrue(capsule.content.contains("- [ ] 买3个鸡蛋"))
        // 待办轨：todo_items 落库一行
        val savedTodos = todoDao.listByCapsuleIdSync(id)
        assertEquals(1, savedTodos.size)
        assertEquals("买3个鸡蛋", savedTodos[0].content)
    }

    @Test
    fun upsertNewTodoOnlyFallsBackToTodoTrack() = runTest {
        val repository = repo()
        val id = repository.upsertCapsuleWithTodos(
            id = null,
            rawContent = "",
            todos = listOf(TodoLineDraft(text = "纯待办", isDone = false)),
            capsuleType = CapsuleTypeValues.ORANGE,
            inputMethod = InputMethodValues.MANUAL,
            source = "web",
        ).getOrThrow()

        assertNotNull(repository.getById(id))
        assertEquals(1, todoDao.listByCapsuleIdSync(id).size)
    }

    @Test
    fun upsertExistingProjectsRowsFromBody_ignoringTodosParam() = runTest {
        val repository = repo()
        val id = repository.insertNew("旧内容", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        todoDao.insertAll(
            listOf(
                TodoItemEntity(
                    capsuleId = id, content = "旧待办", sortOrder = 0,
                    isDone = false, doneAt = null, createdAt = 1L, updatedAt = 1L,
                ),
            ),
        )

        val newTodos = listOf(
            TodoLineDraft(text = "新待办A", isDone = false),
            TodoLineDraft(text = "新待办B", isDone = true),
        )
        val outId = repository.upsertCapsuleWithTodos(
            id = id,
            rawContent = "新内容\n- [ ] 新待办A",
            todos = newTodos,
            capsuleType = CapsuleTypeValues.ORANGE,
            inputMethod = InputMethodValues.MANUAL,
            source = "web",
        ).getOrThrow()

        assertEquals(id, outId)
        assertEquals("新内容\n- [ ] 新待办A", repository.getById(id)!!.content)
        // 25 号 X2：行是正文的投影，todos 入参不再读取——正文只有一条任务行，旧的「旧待办」行被替换掉
        val saved = todoDao.listByCapsuleIdSync(id)
        assertEquals(1, saved.size)
        assertEquals("新待办A", saved[0].content)
        assertFalse(saved[0].isDone)
    }

    @Test
    fun upsertWithBlankContentAndNoTodosFails() = runTest {
        val repository = repo()
        val result = repository.upsertCapsuleWithTodos(
            id = null,
            rawContent = "   ",
            todos = emptyList(),
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = "web",
        )
        assertTrue(result.isFailure)
    }

    // ── 25 号：单一写入口（正文变换 / 带基线保存 / 投影同步 / 存量修复）────────────

    private fun rowsOf(id: String) = todoDao.listByCapsuleIdSync(id).sortedBy { it.sortOrder }

    private fun bodyOf(id: String) = capsuleDao.entities.getValue(id).content

    private fun legacyRow(capsuleId: String, text: String, sortOrder: Int, done: Boolean) = TodoItemEntity(
        capsuleId = capsuleId, content = text, sortOrder = sortOrder, isDone = done,
        doneAt = null, createdAt = 1L, updatedAt = 1L,
    )

    /** I1：行 == 正文的投影（仅 ORANGE 胶囊有投影，X9），序号归一化。 */
    private fun assertProjection(id: String) {
        val capsule = capsuleDao.entities.getValue(id)
        val expected =
            if (capsule.capsuleType == CapsuleTypeValues.ORANGE) TaskLines.parse(capsule.content).map { it.text to it.done }
            else emptyList()
        assertEquals("rows == f(content) for $id", expected, rowsOf(id).map { it.content to it.isDone })
        assertEquals("sortOrder normalized for $id", (0 until expected.size).toList(), rowsOf(id).map { it.sortOrder })
    }

    @Test
    fun contentWritesProjectTaskLines_forOrangeOnly() = runTest {
        val repository = repo()
        val orange = repository.insertNew("周末\n\n- [ ] 买牛奶\n- [x] 回邮件", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        assertEquals(listOf("买牛奶" to false, "回邮件" to true), rowsOf(orange).map { it.content to it.isDone })
        // 新建即已完成：完成时刻无法从正文还原 → null（G4）
        assertNull(rowsOf(orange)[1].doneAt)

        val blue = repository.insertNew("周末\n\n- [ ] 买牛奶", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        assertTrue(rowsOf(blue).isEmpty())
        assertProjection(orange)
        assertProjection(blue)
    }

    @Test
    fun setTodoDone_rewritesBodyMarker_updatesRowInPlace_andPublishesChange() = runTest {
        val repository = repo()
        val id = repository.insertNew("周末\n\n- [ ] 买牛奶\n- [ ] 回邮件", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        val rowIdBefore = rowsOf(id).first().id
        val events = mutableListOf<TodoChange>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            OverlayDataEvents.todoChanged.collect { events += it }
        }

        val change = repository.setTodoDone(id, ordinal = 0, done = true, expectedText = "买牛奶").getOrThrow()

        collectJob.cancel()
        assertEquals(TodoChange(id, 0, true, "买牛奶"), change)
        assertEquals("周末\n\n- [x] 买牛奶\n- [ ] 回邮件", bodyOf(id)) // 只动目标行
        assertEquals(rowIdBefore, rowsOf(id).first().id) // 行 id 保留（原位更新）
        assertTrue(rowsOf(id)[0].isDone)
        assertNotNull(rowsOf(id).first().doneAt)
        assertEquals(listOf(change), events)
        assertProjection(id)
    }

    @Test
    fun setTodoDone_isIdempotentAndSilentWhenAlreadyInState() = runTest {
        val repository = repo()
        val id = repository.insertNew("- [ ] 买牛奶", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web").getOrThrow()
        val events = mutableListOf<TodoChange>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            OverlayDataEvents.todoChanged.collect { events += it }
        }

        repository.setTodoDone(id, 0, done = true).getOrThrow()
        val doneAt = rowsOf(id).single().doneAt
        val again = repository.setTodoDone(id, 0, done = true).getOrThrow() // W2/W3：重复调用结果一致

        assertNull(again)
        assertEquals(doneAt, rowsOf(id).single().doneAt)
        assertEquals(1, events.size)

        repository.setTodoDone(id, 0, done = false).getOrThrow() // 撤销 = 第二次写入（W2）
        collectJob.cancel()
        assertEquals("- [ ] 买牛奶", bodyOf(id))
        assertFalse(rowsOf(id).single().isDone)
        assertEquals(2, events.size)
    }

    @Test
    fun setTodoDone_rejectsStaleText_badIndex_andNonOrangeCapsules() = runTest {
        val repository = repo()
        val id = repository.insertNew("- [ ] 买牛奶", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web").getOrThrow()
        val blue = repository.insertNew("- [ ] 不是待办", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "web").getOrThrow()

        assertTrue(repository.setTodoDone(id, 0, true, expectedText = "已被别处改写").exceptionOrNull() is TodoTextMismatchException)
        assertTrue(repository.setTodoDone(id, 5, true).exceptionOrNull() is TodoIndexException)
        assertTrue(repository.setTodoDone(blue, 0, true).exceptionOrNull() is TodoCapsuleNotOrangeException)
        assertTrue(repository.setTodoDone("missing", 0, true).exceptionOrNull() is CapsuleNotFoundException)

        assertEquals("- [ ] 买牛奶", bodyOf(id))
        assertEquals("- [ ] 不是待办", bodyOf(blue))
        assertFalse(rowsOf(id).single().isDone)
    }

    @Test
    fun sidebarCheck_survivesEditorSave_andKeepsRowIds() = runTest {
        // 25 号 F1 / F2 的回归：侧边栏勾掉后编辑器保存，勾选不回滚、行不被整表重建
        val repository = repo()
        val id = repository.insertNew("周末\n\n- [ ] 买牛奶\n- [ ] 回邮件", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web")
            .getOrThrow()
        repository.setTodoDone(id, 0, done = true).getOrThrow()
        val ids = rowsOf(id).map { it.id }

        val saved = repository.saveCapsule(
            CapsuleSaveDraft(
                id = id, content = bodyOf(id), capsuleType = CapsuleTypeValues.ORANGE,
                inputMethod = InputMethodValues.MANUAL, source = "web", baseContent = bodyOf(id),
            ),
        ).getOrThrow()

        assertTrue(saved is CapsuleSaveOutcome.Saved)
        assertEquals(listOf(true, false), rowsOf(id).map { it.isDone })
        assertEquals(ids, rowsOf(id).map { it.id }) // 任务行没变 → 不重建行
    }

    @Test
    fun saveCapsule_rejectsStaleBaseContent_andWritesNothing() = runTest {
        val repository = repo()
        val id = repository.insertNew("- [ ] 买牛奶", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web").getOrThrow()

        val outcome = repository.saveCapsule(
            CapsuleSaveDraft(
                id = id, content = "- [ ] 被覆盖", capsuleType = CapsuleTypeValues.ORANGE,
                inputMethod = InputMethodValues.MANUAL, source = "web", baseContent = "- [ ] 旧基线",
            ),
        ).getOrThrow()

        assertTrue(outcome is CapsuleSaveOutcome.Conflict)
        assertEquals("- [ ] 买牛奶", bodyOf(id))

        // 不带基线 = 兼容期盲写
        val saved = repository.saveCapsule(
            CapsuleSaveDraft(
                id = id, content = "- [ ] 买牛奶\n- [ ] 回邮件", capsuleType = CapsuleTypeValues.ORANGE,
                inputMethod = InputMethodValues.MANUAL, source = "web",
            ),
        ).getOrThrow()
        assertTrue(saved is CapsuleSaveOutcome.Saved)
        assertEquals(2, rowsOf(id).size)
    }

    @Test
    fun saveCapsule_typeSwitchReprojects_andKeepsMarkersInBody() = runTest {
        val repository = repo()
        val id = repository.insertNew("- [x] a\n- [ ] b", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "web").getOrThrow()

        suspend fun save(type: String) = repository.saveCapsule(
            CapsuleSaveDraft(
                id = id, content = "- [x] a\n- [ ] b", capsuleType = type,
                inputMethod = InputMethodValues.MANUAL, source = "web", baseContent = "- [x] a\n- [ ] b",
            ),
        ).getOrThrow()

        save(CapsuleTypeValues.BLUE)
        assertTrue(rowsOf(id).isEmpty()) // ORANGE → 其他：行清空
        assertEquals("- [x] a\n- [ ] b", bodyOf(id)) // 正文任务行保留为普通清单

        save(CapsuleTypeValues.ORANGE)
        assertEquals(listOf(true, false), rowsOf(id).map { it.isDone }) // 其他 → ORANGE：按正文物化，完成态来自标记
        assertProjection(id)
    }

    @Test
    fun otherContentWriters_stayConsistent() = runTest {
        // upsertDraft（旧浮层草稿）、upsertNoteWithMedia（分享入库）、upsertCapsuleWithTodos 都经同一投影同步
        val repository = repo()
        val draft = repository.upsertDraft(null, "- [ ] a", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "overlay")
            .getOrThrow()!!
        assertEquals(listOf("a"), rowsOf(draft).map { it.content })
        repository.upsertDraft(draft, "没有任务了", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "overlay").getOrThrow()
        assertTrue(rowsOf(draft).isEmpty())

        val shared = repository.upsertNoteWithMedia(null, "- [ ] b", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "share", emptyList())
            .getOrThrow()
        assertEquals(listOf("b"), rowsOf(shared).map { it.content })

        // todos 入参被忽略：行只跟正文走
        val upserted = repository.upsertCapsuleWithTodos(
            id = null, rawContent = "正文\n- [ ] 只有一条",
            todos = listOf(TodoLineDraft("多余的一条", true)),
            capsuleType = CapsuleTypeValues.ORANGE, inputMethod = InputMethodValues.MANUAL, source = "web",
        ).getOrThrow()
        assertEquals(listOf("只有一条"), rowsOf(upserted).map { it.content })
        assertProjection(draft)
        assertProjection(shared)
        assertProjection(upserted)
    }

    @Test
    fun repair_backfillsRowsThatHaveNoBodyTaskLines() = runTest {
        // 真机 c59a7806 形态：ORANGE，正文没有任务行，却有 3 条行（2 条已勾）
        val repository = repo()
        val id = repository.insertNew("实体机待办卡", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "overlay").getOrThrow()
        todoDao.insertAll(
            listOf(
                legacyRow(id, "真机门禁项", 0, done = true),
                legacyRow(id, "语音链路", 1, done = false),
                legacyRow(id, "新增待办验证", 2, done = true),
            ),
        )

        val report = repository.repairTodoProjection().getOrThrow()

        assertEquals("实体机待办卡\n\n- [x] 真机门禁项\n- [ ] 语音链路\n- [x] 新增待办验证", bodyOf(id))
        assertEquals(listOf("真机门禁项", "语音链路", "新增待办验证"), rowsOf(id).map { it.content })
        assertEquals(listOf(true, false, true), rowsOf(id).map { it.isDone })
        assertEquals(listOf(id), report.contentRewritten)
        assertProjection(id)
    }

    @Test
    fun repair_materializesOrange_clearsNonOrange_andNeverLosesText() = runTest {
        val repository = repo()
        // b6904880 形态：ORANGE 正文有任务行、没有行 → 物化。
        // 直写 DAO 模拟存量（经仓库插入会立刻投影，造不出这个形态）
        val orange = "orange-legacy"
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = orange, content = "* [ ] 三安\n* [ ] 打架就打架", capsuleType = CapsuleTypeValues.ORANGE,
                inputMethod = InputMethodValues.MANUAL, triggerSource = "overlay",
                createdAt = 1L, updatedAt = 1L, deletedAt = null, contentMode = ContentModeValues.NOTE,
            ),
        )
        // BLUE 胶囊正文有任务行：按规则保持无行
        val blue = repository.insertNew("- [ ] 不是待办", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "overlay").getOrThrow()
        // BLUE 胶囊却有行，且行文本不在正文里（早期编辑器给任何类型物化的产物）→ 回填正文后清空行
        val stray = repository.insertNew("普通笔记", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "overlay").getOrThrow()
        todoDao.insertAll(listOf(legacyRow(stray, "遗留待办", 0, done = true)))

        val report = repository.repairTodoProjection().getOrThrow()

        assertEquals(listOf("三安", "打架就打架"), rowsOf(orange).map { it.content })
        assertTrue(rowsOf(blue).isEmpty())
        assertEquals("- [ ] 不是待办", bodyOf(blue))
        assertTrue(rowsOf(stray).isEmpty())
        assertEquals("普通笔记\n\n- [x] 遗留待办", bodyOf(stray))
        assertEquals(setOf(orange, stray), report.rowsRealigned.toSet())
        assertEquals(listOf(stray), report.contentRewritten)
    }

    @Test
    fun repair_convertsLegacyTodoModeCapsules() = runTest {
        val repository = repo()
        val id = repository.insertTodoCapsule(
            listOf(TodoLineDraft("a", false), TodoLineDraft("b", true)),
            CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "overlay",
        ).getOrThrow()
        assertEquals(ContentModeValues.TODO, capsuleDao.entities.getValue(id).contentMode)

        repository.repairTodoProjection().getOrThrow()

        assertEquals(ContentModeValues.NOTE, capsuleDao.entities.getValue(id).contentMode)
        assertEquals("- [ ] a\n- [x] b", bodyOf(id))
        assertEquals(listOf(false, true), rowsOf(id).map { it.isDone })
        assertProjection(id)
    }

    @Test
    fun repair_isIdempotent() = runTest {
        val repository = repo()
        val id = repository.insertNew("标题", CapsuleTypeValues.ORANGE, InputMethodValues.MANUAL, "overlay").getOrThrow()
        todoDao.insertAll(listOf(legacyRow(id, "只有轨", 0, done = true)))

        repository.repairTodoProjection().getOrThrow()
        val body = bodyOf(id)
        val rows = rowsOf(id)

        val second = repository.repairTodoProjection().getOrThrow()

        assertTrue(second.contentRewritten.isEmpty())
        assertTrue(second.rowsRealigned.isEmpty())
        assertEquals(body, bodyOf(id))
        assertEquals(rows, rowsOf(id))
    }
}
