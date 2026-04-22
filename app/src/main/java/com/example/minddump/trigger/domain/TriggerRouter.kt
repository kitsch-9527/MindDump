package com.example.minddump.trigger.domain

import com.example.minddump.core.model.CaptureIntent
import kotlinx.coroutines.flow.StateFlow

interface TriggerRouter {
    val latestIntent: StateFlow<CaptureIntent?>

    /** When non-null, UI should navigate to the in-app `editor/{noteId}` route and then clear. */
    val pendingCapsuleDetailId: StateFlow<Long?>

    fun routeFromTrigger(source: String, traceId: String)

    fun consumeCurrentIntent()

    fun requestOpenCapsuleDetail(capsuleId: Long)

    fun consumePendingCapsuleDetail()
}
