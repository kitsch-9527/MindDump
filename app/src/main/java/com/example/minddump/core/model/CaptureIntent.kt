package com.example.minddump.core.model

data class CaptureIntent(
    val source: TriggerSource,
    val traceId: String
)
