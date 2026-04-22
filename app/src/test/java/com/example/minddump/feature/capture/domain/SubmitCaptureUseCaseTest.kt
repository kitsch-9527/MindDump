package com.example.minddump.feature.capture.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.domain.CapsuleMediaItem
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubmitCaptureUseCaseTest {

    private object NoopGateway : CapsuleNoteGateway {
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
        ): Result<Unit> = error("unused")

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
        ): Result<Unit> = error("unused")

        override suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit> =
            error("unused")

        override suspend fun deleteHardById(id: Long) = Unit
    }

    @Test
    fun persistNavNew_todo_empty_lines_noop() = runBlocking {
        val uc = SubmitCaptureUseCase(NoopGateway)
        val r = uc.persistNavNewQuickDraft(
            SubmitCaptureNavPersistParams(
                persistedSource = "home_list",
                editorMode = ContentModeValues.TODO,
                draftRaw = "",
                capsuleType = "blue",
                inputMethod = InputMethodValues.MANUAL,
                navNewDraftId = null,
                navNewDraftContentMode = null,
                todoLines = emptyList(),
                mediaDrafts = emptyList(),
            ),
        )
        assertTrue(r.isSuccess)
    }

    @Test
    fun persistNavNew_note_blank_returns_empty_delta() = runBlocking {
        val uc = SubmitCaptureUseCase(NoopGateway)
        val r = uc.persistNavNewQuickDraft(
            SubmitCaptureNavPersistParams(
                persistedSource = "home_list",
                editorMode = ContentModeValues.NOTE,
                draftRaw = "   \n",
                capsuleType = "blue",
                inputMethod = InputMethodValues.MANUAL,
                navNewDraftId = null,
                navNewDraftContentMode = null,
                todoLines = emptyList(),
                mediaDrafts = emptyList(),
            ),
        )
        assertTrue(r.isSuccess)
        assertTrue(r.getOrNull()!!.assignNavNewDraftId == null)
    }

    private class CountingGateway : CapsuleNoteGateway {
        var insertTodoCalls = 0

        override suspend fun getById(id: Long): FlashCapsule? = null

        override suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem> = emptyList()

        override suspend fun listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem> = emptyList()

        override suspend fun insertTodoCapsule(
            lines: List<TodoLineDraft>,
            capsuleType: String,
            inputMethod: String,
            source: String,
        ): Result<Long> {
            insertTodoCalls++
            return Result.success(55L)
        }

        override suspend fun replaceTodoItems(
            capsuleId: Long,
            lines: List<TodoLineDraft>,
            capsuleType: String,
        ): Result<Unit> = error("unused")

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
        ): Result<Unit> = error("unused")

        override suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit> =
            error("unused")

        override suspend fun deleteHardById(id: Long) = Unit
    }

    @Test
    fun persistNavNew_todo_with_line_inserts() = runBlocking {
        val gw = CountingGateway()
        val uc = SubmitCaptureUseCase(gw)
        val r = uc.persistNavNewQuickDraft(
            SubmitCaptureNavPersistParams(
                persistedSource = "home_list",
                editorMode = ContentModeValues.TODO,
                draftRaw = "",
                capsuleType = "orange",
                inputMethod = InputMethodValues.MANUAL,
                navNewDraftId = null,
                navNewDraftContentMode = null,
                todoLines = listOf(TodoLineDraft("buy milk", false)),
                mediaDrafts = emptyList(),
            ),
        )
        assertTrue(r.isSuccess)
        assertEquals(55L, r.getOrNull()!!.assignNavNewDraftId)
        assertEquals(1, gw.insertTodoCalls)
    }
}
