package com.example.minddump.feature.sharednote.domain

import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.data.local.SyncStatusValues
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.editor.domain.EditorDraft
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteMapperTest {

    @Test
    fun toEditorDraft_maps_capsule_fields() {
        val capsule = FlashCapsule(
            id = 3L,
            content = "body",
            capsuleType = CapsuleTypeValues.GREEN,
            inputMethod = InputMethodValues.MANUAL,
            source = "volume_key",
            createdAt = 10L,
            updatedAt = 20L,
            deletedAt = null,
            noteId = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = ContentModeValues.NOTE,
            voiceRecordingPath = "/tmp/v.wav",
        )
        val draft: EditorDraft = NoteMapper.toEditorDraft(capsule)
        assertEquals(3L, draft.noteId)
        assertEquals("body", draft.rawContent)
        assertEquals(CapsuleTypeValues.GREEN, draft.capsuleType)
        assertEquals(ContentModeValues.NOTE, draft.contentMode)
        assertEquals("volume_key", draft.source)
        assertEquals("/tmp/v.wav", draft.voiceRecordingPath)
    }
}
