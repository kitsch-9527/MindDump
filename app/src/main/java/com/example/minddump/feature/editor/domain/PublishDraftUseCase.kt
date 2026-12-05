package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway

class PublishDraftUseCase(
    private val gateway: CapsuleNoteGateway,
) {
    suspend fun publishCapsuleNavSave(params: PublishNavCapsuleParams): Result<Unit> {
        val editorMode = params.editorMode
        val editId = params.editNoteId
        if (editId == null) {
            return if (editorMode == ContentModeValues.TODO) {
                gateway.insertTodoCapsule(
                    lines = params.todoLines,
                    capsuleType = params.capsuleType,
                    inputMethod = params.inputMethod,
                    source = params.sourcePersisted,
                ).map { }
            } else {
                gateway.upsertNoteWithMedia(
                    id = null,
                    rawContent = params.draft,
                    capsuleType = params.capsuleType,
                    inputMethod = params.inputMethod,
                    source = params.sourcePersisted,
                    items = params.mediaDrafts,
                ).map { }
            }
        }
        val loadedMode = params.loadedContentMode
        return when {
            loadedMode == ContentModeValues.TODO &&
                editorMode == ContentModeValues.NOTE &&
                !params.allowTodoToNoteConversion ->
                Result.failure(IllegalStateException("todo_to_note_confirm_required"))
            loadedMode == ContentModeValues.TODO &&
                editorMode == ContentModeValues.NOTE ->
                gateway.updateExistingNoteWithMedia(
                    editId,
                    params.draft,
                    params.capsuleType,
                    params.mediaDrafts,
                )
            editorMode == ContentModeValues.TODO ->
                gateway.replaceTodoItems(editId, params.todoLines, params.capsuleType)
            else ->
                gateway.updateExistingNoteWithMedia(
                    editId,
                    params.draft,
                    params.capsuleType,
                    params.mediaDrafts,
                )
        }
    }
}

data class PublishNavCapsuleParams(
    val sourcePersisted: String,
    val editNoteId: Long?,
    val editorMode: String,
    val loadedContentMode: String,
    val draft: String,
    val capsuleType: String,
    val inputMethod: String,
    val todoLines: List<TodoLineDraft>,
    val mediaDrafts: List<MediaDraft>,
    val allowTodoToNoteConversion: Boolean,
)
