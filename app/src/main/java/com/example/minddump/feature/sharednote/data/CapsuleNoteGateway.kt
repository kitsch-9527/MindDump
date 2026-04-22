package com.example.minddump.feature.sharednote.data

import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.domain.CapsuleMediaItem
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem

/**
 * Narrow persistence/read surface for capsule-backed flash flows (capture + editor use cases).
 */
interface CapsuleNoteGateway {
    suspend fun getById(id: Long): FlashCapsule?

    suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem>

    suspend fun listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem>

    suspend fun insertTodoCapsule(
        lines: List<TodoLineDraft>,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long>

    suspend fun replaceTodoItems(
        capsuleId: Long,
        lines: List<TodoLineDraft>,
        capsuleType: String,
    ): Result<Unit>

    suspend fun upsertNoteWithMedia(
        id: Long?,
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
        items: List<MediaDraft>,
    ): Result<Long>

    suspend fun updateExistingNoteWithMedia(
        id: Long,
        rawContent: String,
        capsuleType: String,
        items: List<MediaDraft>,
    ): Result<Unit>

    suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit>

    suspend fun deleteHardById(id: Long)
}

class DefaultCapsuleNoteGateway(
    private val repository: CapsuleRepository,
) : CapsuleNoteGateway {
    override suspend fun getById(id: Long): FlashCapsule? = repository.getById(id)

    override suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem> =
        repository.listTodoItemsSync(capsuleId)

    override suspend fun listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem> =
        repository.listMediaItemsSync(capsuleId)

    override suspend fun insertTodoCapsule(
        lines: List<TodoLineDraft>,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long> = repository.insertTodoCapsule(lines, capsuleType, inputMethod, source)

    override suspend fun replaceTodoItems(
        capsuleId: Long,
        lines: List<TodoLineDraft>,
        capsuleType: String,
    ): Result<Unit> = repository.replaceTodoItems(capsuleId, lines, capsuleType)

    override suspend fun upsertNoteWithMedia(
        id: Long?,
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
        items: List<MediaDraft>,
    ): Result<Long> = repository.upsertNoteWithMedia(id, rawContent, capsuleType, inputMethod, source, items)

    override suspend fun updateExistingNoteWithMedia(
        id: Long,
        rawContent: String,
        capsuleType: String,
        items: List<MediaDraft>,
    ): Result<Unit> = repository.updateExistingNoteWithMedia(id, rawContent, capsuleType, items)

    override suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit> =
        repository.updateVoiceRecordingPath(id, path)

    override suspend fun deleteHardById(id: Long) {
        repository.deleteHardById(id)
    }
}
