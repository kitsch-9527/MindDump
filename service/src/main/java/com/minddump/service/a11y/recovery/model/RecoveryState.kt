package com.minddump.service.a11y.recovery.model

enum class RecoveryState {
    HEALTHY,
    A11Y_DISABLED,
    A11Y_ENABLED_BUT_NO_KEY_FILTER,
    NOTIFICATION_BLOCKED,
}

data class AccessibilityHealthSnapshot(
    val serviceEnabled: Boolean,
    val canFilterKeyEvents: Boolean,
    val accessibilityGlobalEnabled: Boolean,
    val evaluatedAtMillis: Long,
)

data class BootRecoveryState(
    val lastBootCheckAt: Long = 0L,
    val lastRecoveryState: RecoveryState = RecoveryState.HEALTHY,
    val pendingInAppPrompt: Boolean = false,
    val lastPromptAt: Long = 0L,
    val lastNotificationPostResult: String = "",
)
