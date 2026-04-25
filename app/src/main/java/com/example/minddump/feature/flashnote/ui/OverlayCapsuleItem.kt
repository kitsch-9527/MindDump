package com.example.minddump.feature.flashnote.ui

import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.ReminderEntity
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem

/**
 * One persisted todo line attached to an overlay feed item.
 */
data class OverlayTodoLine(
    val itemId: Long,
    val text: String,
    val isDone: Boolean,
)

/**
 * Row model for the flash-capsule overlay info panel (B0 feed).
 * Built from active capsules plus upcoming active reminders.
 */
data class OverlayCapsuleItem(
    val capsuleId: Long,
    val content: String,
    /** One of [ContentModeValues]. */
    val contentMode: String,
    val capsuleType: String,
    val inputMethod: String,
    val source: String,
    val createdAt: Long,
    /** Earliest upcoming active reminder for this capsule, if any. */
    val nextActiveReminderId: Long?,
    val nextActiveReminderAtMillis: Long?,
    /** First media URI used by list one-column style preview; null for todo or media-less notes. */
    val firstMediaUri: String? = null,
    /** Populated for [ContentModeValues.TODO] from `capsule_todo_items`; empty for notes. */
    val todoLines: List<OverlayTodoLine> = emptyList(),
) {
    val hasUpcomingReminder: Boolean get() = nextActiveReminderId != null
}

/**
 * Merges active capsules with upcoming active reminders:
 * capsules with a next reminder first (by that reminder time, ascending), then plain todos
 * (by [FlashCapsule.createdAt] descending).
 *
 * Reminders whose capsule is not in [capsules] are ignored (e.g. soft-deleted capsule).
 */
internal fun mergeOverlayCapsuleItems(
    capsules: List<FlashCapsule>,
    upcomingActiveReminders: List<ReminderEntity>,
    todoByCapsule: Map<Long, List<TodoItem>> = emptyMap(),
    firstMediaByCapsule: Map<Long, String> = emptyMap(),
    mediaTokenUriByCapsule: Map<Long, Map<String, String>> = emptyMap(),
): List<OverlayCapsuleItem> {
    if (capsules.isEmpty()) return emptyList()
    val activeIds = capsules.map { it.id }.toHashSet()
    val byCapsule = LinkedHashMap<Long, ReminderEntity>()
    for (r in upcomingActiveReminders) {
        if (r.capsuleId !in activeIds) continue
        val existing = byCapsule[r.capsuleId]
        if (existing == null || r.remindAtMillis < existing.remindAtMillis) {
            byCapsule[r.capsuleId] = r
        }
    }
    val withReminder = mutableListOf<FlashCapsule>()
    val withoutReminder = mutableListOf<FlashCapsule>()
    for (c in capsules) {
        if (byCapsule.containsKey(c.id)) withReminder.add(c) else withoutReminder.add(c)
    }
    withReminder.sortBy { byCapsule[it.id]!!.remindAtMillis }
    withoutReminder.sortByDescending { it.createdAt }

    fun FlashCapsule.toItem(): OverlayCapsuleItem {
        val next = byCapsule[id]
        val todoLines =
            if (contentMode == ContentModeValues.TODO) {
                (todoByCapsule[id] ?: emptyList())
                    .sortedBy { it.sortOrder }
                    .map {
                        OverlayTodoLine(itemId = it.id, text = it.content, isDone = it.isDone)
                    }
            } else {
                emptyList()
            }
        return OverlayCapsuleItem(
            capsuleId = id,
            content = MarkdownMediaAdapter.materializeDisplayMarkdown(
                markdown = content,
                tokenToUri = mediaTokenUriByCapsule[id].orEmpty(),
            ),
            contentMode = contentMode,
            capsuleType = capsuleType,
            inputMethod = inputMethod,
            source = source,
            createdAt = createdAt,
            nextActiveReminderId = next?.id,
            nextActiveReminderAtMillis = next?.remindAtMillis,
            firstMediaUri = firstMediaByCapsule[id].takeUnless {
                contentMode == ContentModeValues.TODO
            },
            todoLines = todoLines,
        )
    }
    return withReminder.map { it.toItem() } + withoutReminder.map { it.toItem() }
}
