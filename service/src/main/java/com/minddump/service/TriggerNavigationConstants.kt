package com.minddump.service

/** Intent extras shared between service components and the app's main activity. */
const val EXTRA_TRIGGER_SOURCE = "extra_trigger_source"
const val EXTRA_TRIGGER_TRACE_ID = "extra_trigger_trace_id"
const val EXTRA_CAPTURE_MODE = "extra_capture_mode"

/** 手势触发时刻（SystemClock.uptimeMillis）：宿主端到端打点（CapturePerf）的零点。 */
const val EXTRA_TRIGGER_EVENT_UPTIME_MS = "extra_trigger_event_uptime_ms"

/** 音量键入口统一落到 SPA Capture；不再启动原生 Compose 浮层。 */
const val ACTION_CAPTURE = "com.minddump.app.action.CAPTURE"
const val CAPTURE_MODE_VOICE = "voice"
const val CAPTURE_MODE_KEYBOARD = "keyboard"
const val EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT = "extra_capsule_overlay_fallback_hint"
const val EXTRA_VOLUME_HOLD_VOICE = "extra_volume_hold_voice"
const val EXTRA_VOLUME_HOLD_SESSION_ID = "extra_volume_hold_session_id"
const val EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS = "extra_volume_hold_autorecord_arm_ms"
const val EXTRA_OPEN_CAPSULE_DETAIL_ID = "com.minddump.extra.OPEN_CAPSULE_DETAIL_ID"
const val EXTRA_OPEN_ROUTE = "com.minddump.extra.OPEN_ROUTE"

const val TRIGGER_SOURCE_VOLUME_KEY = "volume_key"
const val TRIGGER_SOURCE_TILE = "tile"
const val TRIGGER_SOURCE_NOTIFICATION = "notification"
const val TRIGGER_SOURCE_SIDEBAR = "sidebar"

/** Reminder intent actions and extras shared between reminder components. */
object ReminderActions {
    const val FIRE = "com.minddump.reminder.FIRE"
    const val SNOOZE = "com.minddump.reminder.SNOOZE"
    const val COMPLETE = "com.minddump.reminder.COMPLETE"
}

object ReminderExtras {
    const val REMINDER_ID = "reminder_id"
}
