package com.minddump.service.overlay.sidebar

import com.minddump.core.data.local.CapsuleTypeValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 待办区本地状态（Q13/Q14 胶囊收起/展开 + W1–W5 勾掉闭环 + 顺序跟随 feed）。
 * 纯逻辑：Compose 快照状态，无 Android 依赖。
 */
class TodoSectionStateTest {

    private fun pill(id: Long, capsuleId: String = "c1", sortOrder: Int = id.toInt()) = TodoPillUi(
        id = id,
        capsuleId = capsuleId,
        text = "待办$id",
        type = CapsuleTypeValues.ORANGE,
        sortOrder = sortOrder,
    )

    private fun capsule(
        capsuleId: String,
        vararg pending: TodoPillUi,
        completed: List<TodoPillUi> = emptyList(),
        progress: Pair<Int, Int>? = null,
    ) = TodoCapsuleUi(
        capsuleId = capsuleId,
        type = CapsuleTypeValues.ORANGE,
        pinned = false,
        pending = pending.map { it.copy(progress = progress) },
        completed = completed.map { it.copy(progress = progress) },
    )

    private fun stateOf(vararg capsules: TodoCapsuleUi) = TodoSectionState(capsules.toList())

    private fun ids(lines: List<TodoPillUi>) = lines.map { it.id }

    // ── Q14：行 ○ 只勾选，不触发展开/收起 ─────────────────────────────────────

    @Test
    fun `checking a line does not collapse an expanded capsule`() {
        val s = stateOf(capsule("c1", pill(1), pill(2)))
        s.toggleExpand("c1")
        assertTrue(s.isExpanded("c1"))

        assertTrue(s.toggleLine(pill(2))) // 勾掉一条
        assertTrue(s.isExpanded("c1")) // Q14：保持展开

        s.toggleExpand("c1") // 手动收起
        assertFalse(s.isExpanded("c1"))
    }

    @Test
    fun `checking the primary line keeps it visible until it leaves`() {
        val s = stateOf(capsule("c1", pill(1), pill(2)))
        assertTrue(s.toggleLine(pill(1)))
        // 撤销窗内首行仍是首行（划线停留），不立即跳到下一条。
        assertEquals(1L, s.groups().getValue("c1").first().id)

        s.markLeaving(1)
        assertTrue(s.isLeaving(1))
        // 首行离场后才轮到下一条 pending。
        s.lineLeft(1)
        assertEquals(listOf(2L), ids(s.groups().getValue("c1")))
    }

    @Test
    fun `checking one line of a multi-line capsule keeps the capsule expandable`() {
        val a = pill(1)
        val b = pill(2)
        val s = stateOf(capsule("c1", a, b))

        assertTrue(s.toggleLine(a))
        assertFalse(s.isExpanded("c1")) // 原本就收起

        s.toggleExpand("c1") // 撤销窗内仍可展开
        assertTrue(s.isExpanded("c1"))
        assertEquals(listOf(1L, 2L), ids(s.groups().getValue("c1")))
        assertTrue(s.isDone(1))
        assertFalse(s.isDone(2))
    }

    // ── Q14：completed 只读展示 + 去重 + 撤销窗快照 ────────────────────────────

    @Test
    fun `completed rows are exposed separately and deduped against local pending`() {
        val s = stateOf(
            capsule(
                "c1",
                pill(1),
                pill(2),
                completed = listOf(pill(3), pill(4)),
                progress = 2 to 4,
            ),
        )

        assertEquals(listOf(3L, 4L), ids(s.completedFor("c1")))
        assertEquals(2 to 4, s.progressFor("c1"))

        // 勾掉 id=1 后，feed 可能把 id=1 放进 completed；撤销窗内本地 pending 仍有它。
        s.toggleLine(pill(1))
        s.reconcile(
            listOf(
                capsule(
                    "c1",
                    pill(2),
                    completed = listOf(pill(1), pill(3), pill(4)),
                    progress = 3 to 4,
                ),
            ),
        )
        assertEquals(listOf(3L, 4L), ids(s.completedFor("c1"))) // id=1 仍在本地 pending，不重复
        assertEquals(3 to 4, s.progressFor("c1"))

        s.lineLeft(1)
        assertEquals(listOf(1L, 3L, 4L), ids(s.completedFor("c1")))
    }

    @Test
    fun `capsule meta survives feed dropping the capsule during undo window`() {
        val s = stateOf(
            capsule(
                "c1",
                pill(1),
                pill(2),
                completed = listOf(pill(3)),
                progress = 1 to 3,
            ),
        )
        s.toggleLine(pill(1))
        s.toggleLine(pill(2))

        // 全完成：feed 不再返回该胶囊。
        s.reconcile(emptyList())
        assertNotNull(s.capsuleFor("c1"))
        assertEquals(1 to 3, s.progressFor("c1"))
        assertEquals(listOf(3L), ids(s.completedFor("c1")))
        assertEquals(listOf(1L, 2L), ids(s.groups().getValue("c1")))

        s.lineLeft(1)
        s.lineLeft(2)
        assertTrue(s.groups().isEmpty())
        s.reconcile(emptyList())
        assertNull(s.capsuleFor("c1")) // 撤销窗结束、无本地行才清理 meta
    }

    // ── W1–W5 勾掉闭环 ───────────────────────────────────────────────────────

    @Test
    fun `checked line survives the feed dropping it, then leaves`() {
        val a = pill(1)
        val b = pill(2)
        val s = stateOf(capsule("c1", a, b))

        s.toggleLine(a)
        s.reconcile(listOf(capsule("c1", b))) // 落库后 feed 把已勾行移出 pending
        assertEquals(listOf(1L, 2L), ids(s.groups().getValue("c1")))
        assertTrue(s.isDone(1))

        s.markLeaving(1) // 撤销窗到期 → 淡出
        assertTrue(s.isLeaving(1))
        s.lineLeft(1)
        assertEquals(listOf(2L), ids(s.groups().getValue("c1")))
        assertFalse(s.isDone(1))
    }

    @Test
    fun `undo restores the line without flicker and allows checking again`() {
        val a = pill(1)
        val s = stateOf(capsule("c1", a))

        s.toggleLine(a)
        s.reconcile(emptyList())
        assertFalse(s.toggleLine(a)) // 撤销窗内再点 ○ = 撤销（落库 done=false）
        assertFalse(s.isDone(1))
        assertEquals(listOf(1L), ids(s.groups().getValue("c1"))) // feed 回流前行不能闪没

        assertTrue(s.toggleLine(a)) // 可以再次勾掉
    }

    @Test
    fun `snack shows the last checked line and clears when it leaves`() {
        val a = pill(1)
        val b = pill(2)
        val s = stateOf(capsule("c1", a, b))

        s.toggleLine(a)
        assertEquals(a, s.snackPill)
        s.toggleLine(b)
        assertEquals(b, s.snackPill)
        s.undo(b)
        assertNull(s.snackPill)
        s.markLeaving(1)
        s.lineLeft(1)
        assertNull(s.snackPill)
    }

    @Test
    fun `undo window expiring right after an undo does not make the line leave`() {
        val a = pill(1)
        val s = stateOf(capsule("c1", a))
        s.toggleLine(a)
        s.undo(a)
        s.markLeaving(1) // 5s 到点时行已撤销：不能被误判离场
        assertFalse(s.isLeaving(1))
    }

    @Test
    fun `lines removed elsewhere drop out unless they are in the undo window`() {
        val s = stateOf(capsule("c1", pill(1), pill(2), pill(3)))
        s.toggleLine(pill(1))
        s.reconcile(listOf(capsule("c1", pill(2)))) // 3 在别处被删 / 勾掉
        assertEquals(listOf(1L, 2L), ids(s.localPills))
    }

    // ── 顺序：首帧直出 + 跟随 feed（置顶胶囊优先）+ 整胶囊勾完不跳位 ──────────────

    @Test
    fun `first composition renders the seeded pills without a reconcile`() {
        val s = stateOf(capsule("a", pill(1, "a")), capsule("b", pill(2, "b")))
        assertEquals(listOf("a", "b"), s.groups().keys.toList())
    }

    @Test
    fun `capsule order follows the feed so pinned capsules come first`() {
        val s = stateOf(capsule("plain", pill(1, "plain")), capsule("soonPinned", pill(2, "soonPinned")))
        s.reconcile(
            listOf(
                capsule("soonPinned", pill(2, "soonPinned")),
                capsule("plain", pill(1, "plain")),
            ),
        )
        assertEquals(listOf("soonPinned", "plain"), s.groups().keys.toList())
    }

    @Test
    fun `a capsule whose lines are all checked stays in place during the undo window`() {
        val s = stateOf(
            capsule("top", pill(1, "top")),
            capsule("mid", pill(2, "mid")),
            capsule("bottom", pill(3, "bottom")),
        )
        s.toggleLine(pill(2, "mid"))
        s.reconcile(listOf(capsule("top", pill(1, "top")), capsule("bottom", pill(3, "bottom"))))
        assertEquals(listOf("top", "mid", "bottom"), s.groups().keys.toList())
    }

    @Test
    fun `lines of a capsule keep feed order`() {
        val s = TodoSectionState()
        s.reconcile(
            listOf(
                capsule("c", pill(1, "c", 0), pill(2, "c", 1), pill(3, "c", 2)),
            ),
        )
        assertEquals(listOf(1L, 2L, 3L), ids(s.groups().getValue("c")))
    }

    // ── 25 号 S22：写入失败回退乐观态 ───────────────────────────────────────────

    @Test
    fun `a failed check rolls the line back to unchecked`() {
        val s = stateOf(capsule("c1", pill(1)))
        assertTrue(s.toggleLine(pill(1)))
        s.writeFailed(pill(1), applied = true)
        assertFalse(s.isDone(1))
        assertFalse(s.isLeaving(1))
        assertNull(s.snackPill)
        assertEquals(listOf(1L), ids(s.localPills))
    }

    @Test
    fun `a failed undo keeps the line checked`() {
        val s = stateOf(capsule("c1", pill(1)))
        s.toggleLine(pill(1))
        assertFalse(s.toggleLine(pill(1))) // 撤销窗内再点 = 撤销
        s.writeFailed(pill(1), applied = false)
        assertTrue(s.isDone(1))
        assertEquals(pill(1), s.snackPill)
    }

    @Test
    fun `a failed check can be checked again afterwards`() {
        val s = stateOf(capsule("c1", pill(1)))
        s.toggleLine(pill(1))
        s.writeFailed(pill(1), applied = true)
        assertTrue(s.toggleLine(pill(1)))
        assertTrue(s.isDone(1))
    }
}
