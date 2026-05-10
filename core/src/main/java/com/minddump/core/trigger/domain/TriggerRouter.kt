package com.minddump.core.trigger.domain

import com.minddump.core.domain.CaptureIntent
import kotlinx.coroutines.flow.StateFlow

interface TriggerRouter {
    val latestIntent: StateFlow<CaptureIntent?>

    /** When non-null, UI should navigate to the in-app `editor/{noteId}` route and then clear. */
    val pendingCapsuleDetailRequest: StateFlow<CapsuleDetailOpenRequest?>

    fun routeFromTrigger(source: String, traceId: String)

    fun consumeCurrentIntent()

    fun requestOpenCapsuleDetail(capsuleId: String)

    fun consumePendingCapsuleDetail()
}

data class CapsuleDetailOpenRequest(
    val capsuleId: String,
)
