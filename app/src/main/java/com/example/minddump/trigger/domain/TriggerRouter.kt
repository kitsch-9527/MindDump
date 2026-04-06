package com.example.minddump.trigger.domain

import com.example.minddump.core.model.CaptureIntent
import kotlinx.coroutines.flow.StateFlow

interface TriggerRouter {
    val latestIntent: StateFlow<CaptureIntent?>

    fun routeFromTrigger(source: String, traceId: String)

    fun consumeCurrentIntent()
}
