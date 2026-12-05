package com.minddump.core.data

import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.RecentFeedRow
import com.minddump.core.data.local.TodoFeedRow
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TodoProgressRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SidebarFeedRepository（23 号 §3.2/§6.1）：feed/progress 合成、staging 降级。只读——
 * 勾选写入已迁到 CapsuleRepository.setTodoDone（25 号），见 CapsuleRepositoryTest。
 * 纯 JVM 测试（Fake DAO，与 CapsuleRepositoryTest 同风格）；SQL 语义由 Room 编译期校验兜底。
 */
class SidebarFeedRepositoryTest {

    private class FakeTodoItemDao : TodoItemDao {
        var feedRows: List<TodoFeedRow> = emptyList()
        var progressRows: List<TodoProgressRow> = emptyList()
        var recentRows: List<RecentFeedRow> = emptyList()
        var nextId = 1L
        val rowsById = LinkedHashMap<Long, TodoItemEntity>()

        override fun insertAll(items: List<TodoItemEntity>) {
            items.forEach { rowsById[nextId++] = it }
        }

        override fun observeByCapsuleId(capsuleId: String): Flow<List<TodoItemEntity>> =
            flowOf(listByCapsuleIdSync(capsuleId))

        override fun listByCapsuleIdSync(capsuleId: String): List<TodoItemEntity> =
            rowsById.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

        override fun observeTodoItemsForActiveTodoCapsules(): Flow<List<TodoItemEntity>> =
            flowOf(emptyList())

        override fun observeTodoFeedForSidebar(): Flow<List<TodoFeedRow>> = flowOf(feedRows)

        override fun updateRow(item: TodoItemEntity): Int {
            rowsById[item.id] = item
            return 1
        }

        override fun deleteById(id: Long): Int = if (rowsById.remove(id) != null) 1 else 0

        override fun countByCapsuleId(capsuleId: String): Int = 0

        override fun countDoneByCapsuleId(capsuleId: String): Int = 0

        override fun deleteByCapsuleId(capsuleId: String): Int = 0

        override fun observeTodoProgressAll(): Flow<List<TodoProgressRow>> = flowOf(progressRows)

        override fun observeRecentFeedForSidebar(): Flow<List<RecentFeedRow>> = flowOf(recentRows)
    }

    private fun feedRow(
        id: Long,
        capsuleId: String,
        content: String,
        isDone: Boolean,
        sortOrder: Int = 0,
        capsuleType: String = CapsuleTypeValues.ORANGE,
    ): TodoFeedRow = TodoFeedRow(
        id = id,
        capsuleId = capsuleId,
        content = content,
        isDone = isDone,
        sortOrder = sortOrder,
        capsuleType = capsuleType,
    )

    @Test
    fun observeFeed_combinesRowsWithPerCapsuleProgress() = runTest {
        val dao = FakeTodoItemDao()
        dao.feedRows = listOf(
            feedRow(id = 1, capsuleId = "c1", content = "买咖啡豆", isDone = false),
            feedRow(id = 2, capsuleId = "c2", content = "回邮件", isDone = true, capsuleType = CapsuleTypeValues.BLUE),
        )
        dao.progressRows = listOf(
            TodoProgressRow(capsuleId = "c1", totalCount = 5, completedCount = 2),
            TodoProgressRow(capsuleId = "c2", totalCount = 1, completedCount = 1),
        )
        val repo = SidebarFeedRepository(todoItemDao = dao, stagingCountProvider = { null })

        val feed = repo.observeFeed().first()

        assertEquals(listOf("c1", "c2"), feed.rows.map { it.capsuleId })
        assertEquals(5, feed.progressByCapsule.getValue("c1").totalCount)
        assertEquals(2, feed.progressByCapsule.getValue("c1").completedCount)
    }

    @Test
    fun stagingCount_degradesToNullWhenQueryFails() {
        // 22 号未实施（v24）：staging 表不存在 → 降级 null（23 号 §3.3，D4）。
        assertEquals(null, StagingCountProvider {
            throw IllegalStateException("no such table: staging_items")
        }.get())

        // 22 号落地后：INBOX 计数直通。
        assertEquals(3, StagingCountProvider { 3 }.get())
    }

    @Test
    fun stagingCount_repositoryPassesProviderValueThrough() {
        val dao = FakeTodoItemDao()
        assertEquals(5, SidebarFeedRepository(dao, stagingCountProvider = { 5 }).stagingCount())
        assertEquals(null, SidebarFeedRepository(dao, stagingCountProvider = { null }).stagingCount())
    }

    // ── v4 最近胶囊 feed（24 号 §3.3）──────────────────────────────────────────

    private fun recentRow(
        capsuleId: String,
        content: String,
        updatedAt: Long,
        voiceRecordingPath: String? = null,
        capsuleType: String = CapsuleTypeValues.BLUE,
        id: Long = 1,
        mediaCount: Int = 0,
    ): RecentFeedRow = RecentFeedRow(
        id = id,
        capsuleId = capsuleId,
        capsuleType = capsuleType,
        content = content,
        voiceRecordingPath = voiceRecordingPath,
        updatedAt = updatedAt,
        mediaCount = mediaCount,
    )

    @Test
    fun observeRecentFeed_mapsToUiWithPreviewTimeVoice() = runTest {
        val dao = FakeTodoItemDao()
        val now = 1_800_000_000_000L
        dao.recentRows = listOf(
            recentRow(
                capsuleId = "c1",
                content = "  首行内容\n第二行不进预览  ",
                updatedAt = now - 3 * 60_000L,
                voiceRecordingPath = "/data/voice/a.wav",
                capsuleType = CapsuleTypeValues.YELLOW,
            ),
        )
        val repo = SidebarFeedRepository(dao, stagingCountProvider = { null }, nowMs = { now })

        val items = repo.observeRecentFeed().first()

        assertEquals(1, items.size)
        val item = items[0]
        assertEquals("c1", item.capsuleId)
        // preview = 首行去首尾空白（多行只取首行）。
        assertEquals("首行内容", item.preview)
        // 时间片 = RelativeTime（3 分钟前 → 刚刚）。
        assertEquals("刚刚", item.timeLabel)
        // ▶ 判定 = voiceRecordingPath != null（P0-3）。
        assertEquals(true, item.voice)
        assertEquals(CapsuleTypeValues.YELLOW, item.type)
    }

    @Test
    fun observeRecentFeed_voiceFalseWithoutRecordingPath() = runTest {
        val dao = FakeTodoItemDao()
        dao.recentRows = listOf(recentRow(capsuleId = "c1", content = "纯文字", updatedAt = 1L))
        val repo = SidebarFeedRepository(dao, stagingCountProvider = { null })

        val items = repo.observeRecentFeed().first()

        assertEquals(false, items[0].voice)
    }

    @Test
    fun recentPreview_truncatesAt32CharsWithEllipsis() {
        val long = "甲".repeat(40)
        assertEquals("甲".repeat(32) + "…", SidebarFeedRepository.previewOf(long))
        // 32 字整不截断。
        assertEquals("甲".repeat(32), SidebarFeedRepository.previewOf("甲".repeat(32)))
        assertEquals("乙乙乙", SidebarFeedRepository.previewOf("  乙乙乙\n后续行  "))
        assertEquals("", SidebarFeedRepository.previewOf("   \n  "))
    }

    // ── v4 剪贴板一键落笔记（24 号 §3.4 写路径）────────────────────────────────

    @Test
    fun createQuickNote_insertsBlueTextNoteAndPublishesCapsuleCreated() = runTest {
        val dao = FakeTodoItemDao()
        val calls = mutableListOf<List<Any?>>()
        val repo = SidebarFeedRepository(
            todoItemDao = dao,
            stagingCountProvider = { null },
            insertCapsule = { raw, type, inputMethod, source ->
                calls += listOf(raw, type, inputMethod, source)
                Result.success("cid-1")
            },
        )
        val events = mutableListOf<List<String>>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            OverlayDataEvents.capsuleCreated.collect { events += it }
        }

        val result = repo.createQuickNote("剪贴板里的文字")
        collectJob.cancel()

        assertTrue(result.isSuccess)
        assertEquals("cid-1", result.getOrNull())
        // W9 组装：capsuleType=BLUE / inputMethod=MANUAL（值域核对：InputMethodValues 无 TEXT，
        // 剪贴板粘贴归手工录入）/ source=sidebar_clipboard，内容原样透传。
        assertEquals(
            listOf(
                listOf("剪贴板里的文字", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "sidebar_clipboard"),
            ),
            calls,
        )
        // W8：capsuleCreated 携带 capsuleId（bridge → dataChanged{reason:"save"} 值域复用）。
        assertEquals(listOf(listOf("cid-1")), events)
    }

    @Test
    fun createQuickNote_failureDoesNotPublishEvent() = runTest {
        val dao = FakeTodoItemDao()
        val repo = SidebarFeedRepository(
            todoItemDao = dao,
            stagingCountProvider = { null },
            insertCapsule = { _, _, _, _ ->
                Result.failure(EmptyCapsuleContentException())
            },
        )
        val events = mutableListOf<List<String>>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            OverlayDataEvents.capsuleCreated.collect { events += it }
        }

        val result = repo.createQuickNote("   ")
        collectJob.cancel()

        // W9：空白由 insertNew 幂等拒绝（EmptyCapsuleContentException），调用方映射空态 toast。
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyCapsuleContentException)
        assertEquals(emptyList<List<String>>(), events)
    }
}
