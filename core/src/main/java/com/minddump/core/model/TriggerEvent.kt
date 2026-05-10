package com.minddump.core.model

import com.minddump.core.domain.TriggerSource

data class TriggerEvent(
    val source: TriggerSource,
    val traceId: String,
    val occurredAtMs: Long = System.currentTimeMillis(),
)
