package com.example.minddump.app.navigation

const val EXTRA_TRIGGER_SOURCE = "extra_trigger_source"
const val EXTRA_TRIGGER_TRACE_ID = "extra_trigger_trace_id"
/** When true, [com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity] shows a compat hint. */
const val EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT = "extra_capsule_overlay_fallback_hint"

/** Long-press volume capture: hold-to-talk until physical volume key is released. */
const val EXTRA_VOLUME_HOLD_VOICE = "extra_volume_hold_voice"

/** Session id paired with [VolumeHoldVoiceNotifier] for late overlay subscription. */
const val EXTRA_VOLUME_HOLD_SESSION_ID = "extra_volume_hold_session_id"

/**
 * Milliseconds to wait after overlay is ready before starting hold-to-record; 0 means no auto
 * recording (edit-only). Only used when [EXTRA_VOLUME_HOLD_VOICE] is true.
 */
const val EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS = "extra_volume_hold_autorecord_arm_ms"

const val TRIGGER_SOURCE_VOLUME_KEY = "volume_key"
const val TRIGGER_SOURCE_TILE = "tile"
const val TRIGGER_SOURCE_NOTIFICATION = "notification"
/** 主界面列表「添加记录」入口，用于导航参数与持久化来源映射。 */
const val TRIGGER_SOURCE_HOME_LIST = "home_list"
/** 长按 App 图标快捷入口：打开悬浮胶囊信息面板演示页。 */
const val TRIGGER_SOURCE_APP_SHORTCUT_PANEL = "app_shortcut_panel"
/** 侧边胶囊工具条「+」：与长按音量键同一套悬浮快速输入 UI，但不走按住音量自动开麦录音。 */
const val TRIGGER_SOURCE_CAPSULE_TOOLBAR = "capsule_toolbar"

/** 其它应用通过系统「分享」发送到本应用并自动保存（与 DB [FlashCapsuleEntity.source] 一致）。 */
const val TRIGGER_SOURCE_SYSTEM_SHARE = "system_share"
