package com.example.minddump.trigger.domain

import com.example.minddump.core.model.TriggerEvent
import kotlinx.coroutines.flow.Flow

interface TriggerManager {
    val events: Flow<TriggerEvent>

    fun onPressStart(timestampMs: Long = System.currentTimeMillis())

    fun onPressEnd(timestampMs: Long = System.currentTimeMillis())

    fun cancelCurrentPress()
}
