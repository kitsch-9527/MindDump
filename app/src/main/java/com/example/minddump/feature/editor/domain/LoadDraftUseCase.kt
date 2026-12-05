package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.data.CapsuleNotFoundException
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway

class LoadDraftUseCase(
    private val gateway: CapsuleNoteGateway,
) {
    suspend fun execute(noteId: Long): Result<LoadedDraftBundle> {
        val capsule = gateway.getById(noteId) ?: return Result.failure(CapsuleNotFoundException(noteId))
        val todos = gateway.listTodoItemsSync(noteId)
        val media = gateway.listMediaItemsSync(noteId)
        return Result.success(LoadedDraftBundle(capsule = capsule, todos = todos, media = media))
    }
}
