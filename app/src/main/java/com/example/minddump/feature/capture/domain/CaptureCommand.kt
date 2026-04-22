package com.example.minddump.feature.capture.domain

/**
 * Normalized quick-capture input from any surface (nav, overlay, toolbar).
 */
data class CaptureCommand(
    val sourceKey: String,
    val text: String,
    /** Optional voice artifact path after capture pipeline. */
    val voiceRecordingPath: String? = null,
    val capsuleType: String,
    val traceId: String,
)
