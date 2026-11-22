package com.minddump.core.data.todo

import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.TodoItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 投影同步计划（25 号 §6.3）：按序号对位、原位更新、保留行 id；非 ORANGE 胶囊目标恒空（X9）。 */
class TodoProjectionTest {

    private fun row(id: Long, text: String, done: Boolean, sortOrder: Int = 0, doneAt: Long? = null) =
        TodoItemEntity(
            id = id, capsuleId = "c1", content = text, sortOrder = sortOrder, isDone = done,
            doneAt = doneAt, createdAt = 1L, updatedAt = 1L,
        )

    private fun plan(existing: List<TodoItemEntity>, content: String, type: String = CapsuleTypeValues.ORANGE) =
        TodoProjection.plan("c1", existing, TodoProjection.target(type, content), now = 100L)

    @Test
    fun target_isEmptyForNonOrangeCapsules() {
        assertEquals(2, TodoProjection.target(CapsuleTypeValues.ORANGE, "- [ ] a\n- [x] b").size)
        assertTrue(TodoProjection.target(CapsuleTypeValues.BLUE, "- [ ] a\n- [x] b").isEmpty())
    }

    @Test
    fun identicalRows_produceNoPlan() {
        val plan = plan(listOf(row(5, "a", false), row(9, "b", true, sortOrder = 1, doneAt = 7L)), "- [ ] a\n- [x] b")
        assertTrue(plan.isEmpty)
    }

    @Test
    fun markerChange_updatesInPlaceAndStampsDoneAt() {
        val plan = plan(listOf(row(5, "a", false), row(9, "b", false, sortOrder = 1)), "- [x] a\n- [ ] b")
        assertEquals(listOf(5L), plan.updates.map { it.id })
        assertTrue(plan.updates.single().isDone)
        assertEquals(100L, plan.updates.single().doneAt)
        assertTrue(plan.inserts.isEmpty())
        assertTrue(plan.deleteIds.isEmpty())
    }

    @Test
    fun unchecking_clearsDoneAt_andRebuiltDoneRowsStayNull() {
        // 取消勾选：doneAt 清空
        assertNull(plan(listOf(row(5, "a", true, doneAt = 7L)), "- [ ] a").updates.single().doneAt)
        // 行新建且已完成：完成时刻无法从正文还原 → 保持 null（G4）
        val rebuilt = plan(emptyList(), "- [x] a").inserts.single()
        assertTrue(rebuilt.isDone)
        assertNull(rebuilt.doneAt)
    }

    @Test
    fun unchangedDoneRow_keepsItsDoneAt_whenTextChanges() {
        val update = plan(listOf(row(5, "old", true, doneAt = 7L)), "- [x] new").updates.single()
        assertEquals(7L, update.doneAt)
        assertEquals("new", update.content)
    }

    @Test
    fun structuralChange_onlyTouchesTheDifference() {
        val grown = plan(listOf(row(5, "a", false), row(9, "b", false, sortOrder = 1)), "- [ ] a\n- [ ] b\n- [ ] c")
        assertTrue(grown.updates.isEmpty())
        assertEquals("c", grown.inserts.single().content)
        assertEquals(2, grown.inserts.single().sortOrder)

        val shrunk = plan(
            listOf(row(5, "a", false), row(9, "b", false, sortOrder = 1), row(12, "c", false, sortOrder = 2)),
            "- [ ] a",
        )
        assertEquals(listOf(9L, 12L), shrunk.deleteIds)
        assertTrue(shrunk.updates.isEmpty())
    }

    @Test
    fun duplicateSortOrder_isNormalizedByPosition() {
        // 两行 sortOrder 都是 0：按 (sortOrder, id) 排序后对位，第二条的序号被归一化为 1
        val plan = plan(listOf(row(9, "b", false, sortOrder = 0), row(5, "a", false, sortOrder = 0)), "- [ ] a\n- [ ] b")
        assertEquals(listOf(9L), plan.updates.map { it.id })
        assertEquals(1, plan.updates.single().sortOrder)
        assertEquals("b", plan.updates.single().content)
    }

    @Test
    fun switchingToNonOrange_deletesEveryRow() {
        val plan = plan(listOf(row(5, "a", false), row(9, "b", true, sortOrder = 1)), "- [ ] a\n- [x] b", type = CapsuleTypeValues.RED)
        assertEquals(listOf(5L, 9L), plan.deleteIds)
        assertTrue(plan.inserts.isEmpty())
        assertTrue(plan.updates.isEmpty())
    }
}
