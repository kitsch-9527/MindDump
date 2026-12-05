package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway

class UpdateDraftUseCase(
    private val gateway: CapsuleNoteGateway,
) {
    suspend fun updateExisting(
        editId: Long,
        editorMode: String,
        loadedContentMode: String,
        draft: String,
        capsuleType: String,
        todoLines: List<TodoLineDraft>,
        mediaDrafts: List<MediaDraft>,
    ): Result<Unit> =
        when {
            loadedContentMode == ContentModeValues.TODO &&
                editorMode == ContentModeValues.NOTE ->
                gateway.updateExistingNoteWithMedia(editId, draft, capsuleType, mediaDrafts)
            editorMode == ContentModeValues.TODO ->
                gateway.replaceTodoItems(editId, todoLines, capsuleType)
            else ->
                gateway.updateExistingNoteWithMedia(editId, draft, capsuleType, mediaDrafts)
        }
}
