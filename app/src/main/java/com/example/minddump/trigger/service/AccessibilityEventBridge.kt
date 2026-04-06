package com.example.minddump.trigger.service

import com.example.minddump.core.model.TriggerEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object AccessibilityEventBridge {
    private val _events = MutableSharedFlow<TriggerEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<TriggerEvent> = _events.asSharedFlow()

    fun publish(event: TriggerEvent) {
        _events.tryEmit(event)
    }
}
