package com.minddump.service

/** Intent extras shared between service components and the app's main activity. */
const val EXTRA_TRIGGER_SOURCE = "extra_trigger_source"
const val EXTRA_TRIGGER_TRACE_ID = "extra_trigger_trace_id"
const val EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT = "extra_capsule_overlay_fallback_hint"
const val EXTRA_VOLUME_HOLD_VOICE = "extra_volume_hold_voice"
const val EXTRA_VOLUME_HOLD_SESSION_ID = "extra_volume_hold_session_id"
const val EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS = "extra_volume_hold_autorecord_arm_ms"
const val EXTRA_OPEN_CAPSULE_DETAIL_ID = "com.minddump.extra.OPEN_CAPSULE_DETAIL_ID"

const val TRIGGER_SOURCE_VOLUME_KEY = "volume_key"
const val TRIGGER_SOURCE_TILE = "tile"
const val TRIGGER_SOURCE_NOTIFICATION = "notification"

/** Reminder intent actions and extras shared between reminder components. */
object ReminderActions {
    const val FIRE = "com.minddump.reminder.FIRE"
    const val SNOOZE = "com.minddump.reminder.SNOOZE"
    const val COMPLETE = "com.minddump.reminder.COMPLETE"
}

object ReminderExtras {
    const val REMINDER_ID = "reminder_id"
}
