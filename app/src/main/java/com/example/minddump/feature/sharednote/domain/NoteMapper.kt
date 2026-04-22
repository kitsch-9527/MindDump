package com.example.minddump.feature.sharednote.domain

import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.editor.domain.EditorDraft

/**
 * Maps persistence capsule rows into editor-facing drafts.
 */
object NoteMapper {
    fun toEditorDraft(capsule: FlashCapsule): EditorDraft =
        EditorDraft(
            noteId = capsule.id,
            rawContent = capsule.content,
            capsuleType = capsule.capsuleType,
            contentMode = capsule.contentMode,
            source = capsule.source,
            voiceRecordingPath = capsule.voiceRecordingPath,
        )
}
