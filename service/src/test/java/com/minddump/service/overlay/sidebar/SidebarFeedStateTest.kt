package com.minddump.service.overlay.sidebar

import com.minddump.core.data.RecentCapsuleUi
import com.minddump.core.data.SidebarTodoFeed
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.TodoFeedRow
import com.minddump.core.data.local.TodoProgressRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧边栏 feed → 面板状态派生（Q13/Q14）：
 * 最多 5 个待办胶囊；组内 pending/completed 分离；区头全量已完成/总数。
 */
class SidebarFeedStateTest {

    private fun row(
        id: Long,
        capsuleId: String,
        content: String,
        isDone: Boolean,
        sortOrder: Int = 0,
        capsuleType: String = CapsuleTypeValues.ORANGE,
        isPinned: Boolean = false,
    ): TodoFeedRow = TodoFeedRow(
        id = id,
        capsuleId = capsuleId,
        content = content,
        isDone = isDone,
        sortOrder = sortOrder,
        capsuleType = capsuleType,
        isPinned = isPinned,
    )

    @Test
    fun derive_splitsPendingAndCompleted_andUsesGlobalCounts() {
        val feed = SidebarTodoFeed(
            rows = listOf(
                row(id = 1, capsuleId = "c1", content = "买咖啡豆", isDone = false),
                row(id = 2, capsuleId = "c1", content = "回邮件", isDone = true, sortOrder = 1),
                row(id = 3, capsuleId = "c2", content = "预约牙医", isDone = false),
            ),
            progressByCapsule = emptyMap(),
        )

        val state = SidebarFeedState.of(feed, stagingBadge = null)

        assertEquals(listOf("c1", "c2"), state.capsules.map { it.capsuleId })
        assertEquals(listOf(1L), state.capsules[0].pending.map { it.id })
        assertEquals(listOf(2L), state.capsules[0].completed.map { it.id })
        assertEquals(listOf(3L), state.capsules[1].pending.map { it.id })
        assertTrue(state.capsules[1].completed.isEmpty())
        // 区头按全量行：1 条已完成 / 3 条总。
        assertEquals(1, state.completedCount)
        assertEquals(3, state.totalCount)
        assertNull(state.stagingBadge)
    }

    @Test
    fun derive_selectsAtMostFiveCapsulesWithPendingRows() {
        val rows = (1L..6L).map { id ->
            row(id = id, capsuleId = "c$id", content = "待办$id", isDone = false)
        }
        val feed = SidebarTodoFeed(rows = rows, progressByCapsule = emptyMap())

        val state = SidebarFeedState.of(feed, stagingBadge = null)

        assertEquals(SidebarFeedState.MAX_CAPSULES, state.capsules.size)
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5"), state.capsules.map { it.capsuleId })
        // 区头不被 5 胶囊上限截断。
        assertEquals(6, state.totalCount)
        assertEquals(0, state.completedCount)
    }

    @Test
    fun derive_keepsEveryRowOfSelectedMultiTodoCapsule() {
        // 一个胶囊 12 条待办仍算 1 个胶囊；pending 全部保留（Q13 按胶囊计上限）。
        val rows = (1L..12L).map { id ->
            row(id = id, capsuleId = "big", content = "待办$id", isDone = false, sortOrder = id.toInt())
        }
        val feed = SidebarTodoFeed(rows = rows, progressByCapsule = emptyMap())

        val state = SidebarFeedState.of(feed, stagingBadge = null)

        assertEquals(1, state.capsules.size)
        assertEquals((1L..12L).toList(), state.capsules[0].pending.map { it.id })
        assertTrue(state.capsules[0].completed.isEmpty())
    }

    @Test
    fun derive_putsPinnedCapsuleGroupsFirst_andKeepsFeedOrderWithinGroups() {
        // 置顶胶囊组整体排到最前；组内保持 feed 顺序。
        val feed = SidebarTodoFeed(
            rows = listOf(
                row(id = 1, capsuleId = "recent", content = "未置顶·最近更新", isDone = false),
                row(id = 2, capsuleId = "pinnedA", content = "置顶 A-0", isDone = false, sortOrder = 0, isPinned = true),
                row(id = 3, capsuleId = "older", content = "未置顶·较旧", isDone = false),
                row(id = 4, capsuleId = "pinnedA", content = "置顶 A-1", isDone = false, sortOrder = 1, isPinned = true),
                row(id = 5, capsuleId = "pinnedB", content = "置顶 B-0", isDone = false, sortOrder = 0, isPinned = true),
            ),
            progressByCapsule = emptyMap(),
        )

        val state = SidebarFeedState.of(feed, stagingBadge = null)

        assertEquals(listOf("pinnedA", "pinnedB", "recent", "older"), state.capsules.map { it.capsuleId })
        assertEquals(listOf(2L, 4L, 5L, 1L, 3L), state.capsules.flatMap { c -> c.pending.map { it.id } })
    }

    @Test
    fun derive_excludesAllDoneCapsuleFromTodoCapsules_butCountsItsRows() {
        val feed = SidebarTodoFeed(
            rows = listOf(
                row(id = 1, capsuleId = "done", content = "已完成", isDone = true),
                row(id = 2, capsuleId = "active", content = "未完成", isDone = false),
            ),
            progressByCapsule = emptyMap(),
        )

        val state = SidebarFeedState.of(feed, stagingBadge = null)

        assertEquals(listOf("active"), state.capsules.map { it.capsuleId })
        // 全完成胶囊归最近区，但区头全局计数仍包含它。
        assertEquals(1, state.completedCount)
        assertEquals(2, state.totalCount)
    }

    @Test
    fun derive_mergesPerCapsuleProgress() {
        val feed = SidebarTodoFeed(
            rows = listOf(
                row(id = 1, capsuleId = "c1", content = "买咖啡豆", isDone = false),
                row(id = 2, capsuleId = "c2", content = "无进度行", isDone = false, capsuleType = CapsuleTypeValues.BLUE),
            ),
            progressByCapsule = mapOf(
                "c1" to TodoProgressRow(capsuleId = "c1", totalCount = 5, completedCount = 2),
            ),
        )

        val state = SidebarFeedState.of(feed, stagingBadge = null)

        // 胶囊 chip / 无障碍「2/5」：completed to total。
        assertEquals(2 to 5, state.capsules.first { it.capsuleId == "c1" }.progress)
        // 无 progress 行 → null（UI 用可见行兜底）。
        assertEquals(null, state.capsules.first { it.capsuleId == "c2" }.progress)
    }

    @Test
    fun derive_keepsPendingWithinSafetyBudget() {
        val rows = (1L..201L).map { id ->
            row(id = id, capsuleId = "big", content = "待办$id", isDone = false, sortOrder = id.toInt())
        }
        val state = SidebarFeedState.of(
            SidebarTodoFeed(rows = rows, progressByCapsule = emptyMap()),
            stagingBadge = null,
        )

        assertEquals(SidebarFeedState.PILL_SAFETY_LIMIT, state.capsules.single().pending.size)
        // 计数仍是全量，不受安全截断影响。
        assertEquals(201, state.totalCount)
    }

    @Test
    fun derive_isStableForIdenticalFeedContent() {
        // DIFF（23 号 §6.1 / R1 防重组抖动）：同内容两次派生必须结构相等。
        val build = {
            SidebarTodoFeed(
                rows = listOf(row(id = 1, capsuleId = "c1", content = "买咖啡豆", isDone = false)),
                progressByCapsule = mapOf(
                    "c1" to TodoProgressRow(capsuleId = "c1", totalCount = 5, completedCount = 2),
                ),
            )
        }
        val a = SidebarFeedState.of(build(), stagingBadge = null)
        val b = SidebarFeedState.of(build(), stagingBadge = null)

        assertEquals(a, b)
    }

    @Test
    fun recentCapsuleUi_isStableForIdenticalContent() {
        // recent DIFF（24 号 §6.1）：同内容两次合成必须结构相等。
        val build = {
            listOf(
                RecentCapsuleUi(
                    capsuleId = "c1",
                    type = CapsuleTypeValues.BLUE,
                    preview = "随手记一条",
                    voice = true,
                    timeLabel = "刚刚",
                    updatedAt = 1_800_000_000_000L,
                ),
            )
        }

        assertEquals(build(), build())
    }
}
