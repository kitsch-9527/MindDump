package com.minddump.app.navigation

const val EXTRA_TRIGGER_SOURCE = "extra_trigger_source"
const val EXTRA_TRIGGER_TRACE_ID = "extra_trigger_trace_id"

/** When true, FlashNoteOverlayActivity shows a compat hint. */
const val EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT = "extra_capsule_overlay_fallback_hint"

/** Long-press volume capture: hold-to-talk until physical volume key is released. */
const val EXTRA_VOLUME_HOLD_VOICE = "extra_volume_hold_voice"

/** Session id paired with VolumeHoldVoiceNotifier for late overlay subscription. */
const val EXTRA_VOLUME_HOLD_SESSION_ID = "extra_volume_hold_session_id"

/**
 * Milliseconds to wait after overlay is ready before starting hold-to-record;
 * 0 means no auto recording (edit-only).
 */
const val EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS = "extra_volume_hold_autorecord_arm_ms"

const val TRIGGER_SOURCE_VOLUME_KEY = "volume_key"
const val TRIGGER_SOURCE_TILE = "tile"
const val TRIGGER_SOURCE_NOTIFICATION = "notification"
const val TRIGGER_SOURCE_HOME_LIST = "home_list"
const val TRIGGER_SOURCE_APP_SHORTCUT_PANEL = "app_shortcut_panel"
const val TRIGGER_SOURCE_CAPSULE_TOOLBAR = "capsule_toolbar"
const val TRIGGER_SOURCE_SMART_SIDEBAR = "smart_sidebar"
const val TRIGGER_SOURCE_SYSTEM_SHARE = "system_share"
