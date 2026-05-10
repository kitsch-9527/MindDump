package com.minddump.core.domain

data class CaptureIntent(
    val source: TriggerSource,
    val traceId: String,
    val text: String,
    val capsuleType: String,
)

enum class TriggerSource {
    VOLUME_KEY,
    TILE,
    NOTIFICATION,
    APP_SHORTCUT_PANEL,
}
