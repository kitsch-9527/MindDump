package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.domain.CapsuleMediaItem
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDraftUseCaseTest {

    private class SpyGateway(
        var updateNoteCalls: Int = 0,
        var replaceTodoCalls: Int = 0,
    ) : CapsuleNoteGateway {
        override suspend fun getById(id: Long): FlashCapsule? = null

        override suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem> = emptyList()

        override suspend fun listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem> = emptyList()

        override suspend fun insertTodoCapsule(
            lines: List<TodoLineDraft>,
            capsuleType: String,
            inputMethod: String,
            source: String,
        ): Result<Long> = error("unused")

        override suspend fun replaceTodoItems(
            capsuleId: Long,
            lines: List<TodoLineDraft>,
            capsuleType: String,
        ): Result<Unit> {
            replaceTodoCalls++
            assertEquals(9L, capsuleId)
            assertEquals(1, lines.size)
            return Result.success(Unit)
        }

        override suspend fun upsertNoteWithMedia(
            id: Long?,
            rawContent: String,
            capsuleType: String,
            inputMethod: String,
            source: String,
            items: List<MediaDraft>,
        ): Result<Long> = error("unused")

        override suspend fun updateExistingNoteWithMedia(
            id: Long,
            rawContent: String,
            capsuleType: String,
            items: List<MediaDraft>,
        ): Result<Unit> {
            updateNoteCalls++
            assertEquals(7L, id)
            assertEquals("hello", rawContent)
            return Result.success(Unit)
        }

        override suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit> =
            error("unused")

        override suspend fun deleteHardById(id: Long) = error("unused")
    }

    @Test
    fun updateExisting_note_mode_calls_updateExistingNoteWithMedia() = runBlocking {
        val gw = SpyGateway()
        val uc = UpdateDraftUseCase(gw)
        val r = uc.updateExisting(
            editId = 7L,
            editorMode = ContentModeValues.NOTE,
            loadedContentMode = ContentModeValues.NOTE,
            draft = "hello",
            capsuleType = "blue",
            todoLines = emptyList(),
            mediaDrafts = emptyList(),
        )
        assertTrue(r.isSuccess)
        assertEquals(1, gw.updateNoteCalls)
        assertEquals(0, gw.replaceTodoCalls)
    }

    @Test
    fun updateExisting_todo_mode_calls_replaceTodoItems() = runBlocking {
        val gw = SpyGateway()
        val uc = UpdateDraftUseCase(gw)
        val r = uc.updateExisting(
            editId = 9L,
            editorMode = ContentModeValues.TODO,
            loadedContentMode = ContentModeValues.TODO,
            draft = "",
            capsuleType = "orange",
            todoLines = listOf(TodoLineDraft("a", false)),
            mediaDrafts = emptyList(),
        )
        assertTrue(r.isSuccess)
        assertEquals(0, gw.updateNoteCalls)
        assertEquals(1, gw.replaceTodoCalls)
    }
}
