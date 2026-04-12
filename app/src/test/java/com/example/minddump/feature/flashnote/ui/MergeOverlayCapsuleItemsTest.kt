package com.example.minddump.feature.flashnote.ui

import com.example.minddump.feature.capsule.data.local.ReminderEntity
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.data.local.SyncStatusValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeOverlayCapsuleItemsTest {

    @Test
    fun emptyCapsules_returnsEmpty() {
        assertTrue(mergeOverlayCapsuleItems(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun capsulesWithReminders_sortedByReminderTimeThenTodosByCreatedAtDesc() {
        val c1 = capsule(id = 1L, createdAt = 300L)
        val c2 = capsule(id = 2L, createdAt = 200L)
        val c3 = capsule(id = 3L, createdAt = 100L)
        val capsules = listOf(c1, c2, c3)
        val rLate = reminder(id = 10L, capsuleId = 1L, at = 5000L)
        val rEarly = reminder(id = 11L, capsuleId = 2L, at = 1000L)
        val merged = mergeOverlayCapsuleItems(capsules, listOf(rLate, rEarly))
        assertEquals(listOf(2L, 1L, 3L), merged.map { it.capsuleId })
        assertEquals(11L, merged[0].nextActiveReminderId)
        assertEquals(10L, merged[1].nextActiveReminderId)
        assertEquals(null, merged[2].nextActiveReminderId)
    }

    @Test
    fun remindersForUnknownOrInactiveCapsule_areIgnored() {
        val c = capsule(id = 1L, createdAt = 10L)
        val orphan = reminder(id = 99L, capsuleId = 999L, at = 100L)
        val merged = mergeOverlayCapsuleItems(listOf(c), listOf(orphan))
        assertEquals(1, merged.size)
        assertEquals(false, merged[0].hasUpcomingReminder)
    }

    @Test
    fun multipleRemindersForSameCapsule_usesEarliestRemindAt() {
        val c = capsule(id = 1L, createdAt = 50L)
        val early = reminder(id = 1L, capsuleId = 1L, at = 100L)
        val late = reminder(id = 2L, capsuleId = 1L, at = 900L)
        val merged = mergeOverlayCapsuleItems(listOf(c), listOf(late, early))
        assertEquals(1L, merged.single().nextActiveReminderId)
        assertEquals(100L, merged.single().nextActiveReminderAtMillis)
    }

    @Test
    fun noReminders_sortedByCreatedAtDescending() {
        val old = capsule(id = 1L, createdAt = 100L)
        val mid = capsule(id = 2L, createdAt = 200L)
        val newest = capsule(id = 3L, createdAt = 300L)
        val merged = mergeOverlayCapsuleItems(listOf(old, newest, mid), emptyList())
        assertEquals(listOf(3L, 2L, 1L), merged.map { it.capsuleId })
    }

    @Test
    fun sameReminderTime_preservesCapsuleListOrder() {
        val c1 = capsule(id = 1L, createdAt = 300L)
        val c2 = capsule(id = 2L, createdAt = 100L)
        val t = 5000L
        val merged = mergeOverlayCapsuleItems(
            listOf(c1, c2),
            listOf(
                reminder(id = 10L, capsuleId = 1L, at = t),
                reminder(id = 11L, capsuleId = 2L, at = t),
            ),
        )
        assertEquals(listOf(1L, 2L), merged.map { it.capsuleId })
    }

    @Test
    fun todoCapsule_mergesTodoLinesFromMap() {
        val todoCap = capsule(id = 1L, createdAt = 10L, contentMode = ContentModeValues.TODO)
        val todos = listOf(
            TodoItem(10L, 1L, "a", 0, false, null),
            TodoItem(11L, 1L, "b", 1, true, 99L),
        )
        val merged = mergeOverlayCapsuleItems(listOf(todoCap), emptyList(), mapOf(1L to todos))
        assertEquals(2, merged.single().todoLines.size)
        assertEquals(10L, merged.single().todoLines[0].itemId)
        assertEquals("a", merged.single().todoLines[0].text)
        assertTrue(merged.single().todoLines[1].isDone)
    }

    @Test
    fun mixedRemindersAndTodos_remindersFirstThenTodosByCreatedAtDesc() {
        val withR = capsule(id = 1L, createdAt = 999L)
        val plainNew = capsule(id = 2L, createdAt = 400L)
        val plainOld = capsule(id = 3L, createdAt = 100L)
        val r = reminder(id = 5L, capsuleId = 1L, at = 2000L)
        val merged = mergeOverlayCapsuleItems(
            listOf(plainOld, withR, plainNew),
            listOf(r),
        )
        assertEquals(listOf(1L, 2L, 3L), merged.map { it.capsuleId })
    }

    private fun capsule(
        id: Long,
        createdAt: Long,
        contentMode: String = ContentModeValues.NOTE,
    ) = FlashCapsule(
        id = id,
        content = "c$id",
        capsuleType = CapsuleTypeValues.YELLOW,
        inputMethod = InputMethodValues.MANUAL,
        source = "test",
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = null,
        noteId = null,
        syncStatus = SyncStatusValues.LOCAL_ONLY,
        contentMode = contentMode,
    )

    private fun reminder(id: Long, capsuleId: Long, at: Long) = ReminderEntity(
        id = id,
        capsuleId = capsuleId,
        remindAtMillis = at,
        timezoneId = "UTC",
        status = ReminderStatusValues.ACTIVE,
        createdAt = 0L,
        updatedAt = 0L,
    )
}
