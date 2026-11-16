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
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TodoProgressRow
import com.minddump.core.data.media.AttachmentStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

    override fun updateDone(id: Long, isDone: Boolean, doneAt: Long?, updatedAt: Long): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(isDone = isDone, doneAt = doneAt, updatedAt = updatedAt)
        return 1
    }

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

    override fun observeFirstMediaForActiveCapsules(): Flow<List<CapsuleFirstMediaRow>> = flowOf(emptyList())

    override fun observeMediaForActiveCapsules(): Flow<List<CapsuleActiveMediaRow>> = flowOf(emptyList())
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
    fun upsertExistingUpdatesContentAndReplacesTodos() = runTest {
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
        val saved = todoDao.listByCapsuleIdSync(id)
        assertEquals(2, saved.size)
        assertEquals("新待办A", saved[0].content)
        assertTrue(saved[1].isDone)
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
}
