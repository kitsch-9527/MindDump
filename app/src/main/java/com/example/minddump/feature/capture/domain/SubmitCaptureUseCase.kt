package com.example.minddump.feature.capture.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.flashnote.data.trimmedNonBlankContent
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import com.example.minddump.feature.sharednote.domain.NoteValidator

/**
 * Persists new-nav autosave drafts for capsule-backed quick capture (todo or note + media).
 */
class SubmitCaptureUseCase(
    private val gateway: CapsuleNoteGateway,
) {
    suspend fun persistNavNewQuickDraft(params: SubmitCaptureNavPersistParams): Result<NavSessionDelta> {
        val editorMode = params.editorMode
        val todoLines = params.todoLines
        if (editorMode == ContentModeValues.TODO) {
            if (!NoteValidator.hasAnyTodoLine(todoLines)) return Result.success(NavSessionDelta())
            val id = params.navNewDraftId
            return if (id == null) {
                gateway.insertTodoCapsule(
                    lines = todoLines,
                    capsuleType = params.capsuleType,
                    inputMethod = params.inputMethod,
                    source = params.persistedSource,
                ).map { newId ->
                    NavSessionDelta(
                        assignNavNewDraftId = newId,
                        assignNavNewDraftContentMode = ContentModeValues.TODO,
                    )
                }
            } else {
                gateway.replaceTodoItems(id, todoLines, params.capsuleType).map {
                    NavSessionDelta(assignNavNewDraftContentMode = ContentModeValues.TODO)
                }
            }
        }
        if (trimmedNonBlankContent(params.draftRaw) == null) return Result.success(NavSessionDelta())
        val id = params.navNewDraftId
        return if (id == null || params.navNewDraftContentMode == ContentModeValues.TODO) {
            gateway.upsertNoteWithMedia(
                id = id,
                rawContent = params.draftRaw,
                capsuleType = params.capsuleType,
                inputMethod = params.inputMethod,
                source = params.persistedSource,
                items = params.mediaDrafts,
            ).map { newId ->
                NavSessionDelta(
                    assignNavNewDraftId = newId,
                    assignNavNewDraftContentMode = ContentModeValues.NOTE,
                )
            }
        } else {
            gateway.updateExistingNoteWithMedia(
                id,
                params.draftRaw,
                params.capsuleType,
                params.mediaDrafts,
            ).map {
                NavSessionDelta(assignNavNewDraftContentMode = ContentModeValues.NOTE)
            }
        }
    }
}

data class NavSessionDelta(
    val assignNavNewDraftId: Long? = null,
    val assignNavNewDraftContentMode: String? = null,
)

data class SubmitCaptureNavPersistParams(
    val persistedSource: String,
    val editorMode: String,
    val draftRaw: String,
    val capsuleType: String,
    val inputMethod: String,
    val navNewDraftId: Long?,
    val navNewDraftContentMode: String?,
    val todoLines: List<TodoLineDraft>,
    val mediaDrafts: List<MediaDraft>,
)
