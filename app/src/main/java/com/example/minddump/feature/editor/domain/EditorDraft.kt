package com.example.minddump.feature.editor.domain

/**
 * Editor-facing snapshot of a capsule row (before todos/media are merged in the ViewModel).
 */
data class EditorDraft(
    val noteId: Long,
    val rawContent: String,
    val capsuleType: String,
    val contentMode: String,
    val source: String,
    val voiceRecordingPath: String?,
)
