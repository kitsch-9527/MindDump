package com.minddump.core.trigger.domain

import com.minddump.core.model.TriggerEvent
import kotlinx.coroutines.flow.Flow

interface TriggerManager {
    val events: Flow<TriggerEvent>

    fun onPressStart(timestampMs: Long = System.currentTimeMillis())

    /**
     * @return true if the caller should replay one short-press volume step (gesture was a short press).
     */
    fun onPressEnd(timestampMs: Long = System.currentTimeMillis()): Boolean

    fun cancelCurrentPress()
}
