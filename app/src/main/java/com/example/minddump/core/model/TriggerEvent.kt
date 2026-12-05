package com.example.minddump.core.model

data class TriggerEvent(
    val source: TriggerSource,
    val traceId: String,
    val occurredAtMs: Long = System.currentTimeMillis()
)

enum class TriggerSource {
    VOLUME_KEY,
    TILE,
    NOTIFICATION,
    APP_SHORTCUT_PANEL,
}
