package com.example.minddump.feature.flashnote.ui

import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.ReminderEntity
import com.example.minddump.feature.capsule.domain.FlashCapsule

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
        return OverlayCapsuleItem(
            capsuleId = id,
            content = content,
            contentMode = contentMode,
            capsuleType = capsuleType,
            inputMethod = inputMethod,
            source = source,
            createdAt = createdAt,
            nextActiveReminderId = next?.id,
            nextActiveReminderAtMillis = next?.remindAtMillis,
        )
    }
    return withReminder.map { it.toItem() } + withoutReminder.map { it.toItem() }
}
