package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.domain.CapsuleMediaItem
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class PublishDraftUseCaseTest {

    private class SpyGateway(
        private val onInsertTodo: (() -> Unit)? = null,
        private val onUpsert: (() -> Unit)? = null,
    ) : CapsuleNoteGateway {
        override suspend fun getById(id: Long): FlashCapsule? = null

        override suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem> = emptyList()

        override suspend fun listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem> = emptyList()

        override suspend fun insertTodoCapsule(
            lines: List<TodoLineDraft>,
            capsuleType: String,
            inputMethod: String,
            source: String,
        ): Result<Long> {
            onInsertTodo?.invoke()
            return Result.success(100L)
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
        ): Result<Long> {
            onUpsert?.invoke()
            return Result.success(200L)
        }

        override suspend fun updateExistingNoteWithMedia(
            id: Long,
            rawContent: String,
            capsuleType: String,
            items: List<MediaDraft>,
        ): Result<Unit> = error("unused")

        override suspend fun updateVoiceRecordingPath(id: Long, path: String?): Result<Unit> =
            error("unused")

        override suspend fun deleteHardById(id: Long) = error("unused")
    }

    @Test
    fun publish_new_todo_inserts() = runBlocking {
        var called = false
        val gw = SpyGateway(onInsertTodo = { called = true })
        val uc = PublishDraftUseCase(gw)
        val r = uc.publishCapsuleNavSave(
            PublishNavCapsuleParams(
                sourcePersisted = "home",
                editNoteId = null,
                editorMode = ContentModeValues.TODO,
                loadedContentMode = ContentModeValues.NOTE,
                draft = "",
                capsuleType = "orange",
                inputMethod = InputMethodValues.MANUAL,
                todoLines = listOf(TodoLineDraft("x", false)),
                mediaDrafts = emptyList(),
                allowTodoToNoteConversion = false,
            ),
        )
        assertTrue(r.isSuccess)
        assertTrue(called)
    }

    @Test
    fun publish_new_note_upserts() = runBlocking {
        var called = false
        val gw = SpyGateway(onUpsert = { called = true })
        val uc = PublishDraftUseCase(gw)
        val r = uc.publishCapsuleNavSave(
            PublishNavCapsuleParams(
                sourcePersisted = "home",
                editNoteId = null,
                editorMode = ContentModeValues.NOTE,
                loadedContentMode = ContentModeValues.NOTE,
                draft = "hi",
                capsuleType = "blue",
                inputMethod = InputMethodValues.MANUAL,
                todoLines = emptyList(),
                mediaDrafts = emptyList(),
                allowTodoToNoteConversion = false,
            ),
        )
        assertTrue(r.isSuccess)
        assertTrue(called)
    }

    @Test
    fun publish_todo_to_note_without_allow_fails() = runBlocking {
        val gw = SpyGateway()
        val uc = PublishDraftUseCase(gw)
        val r = uc.publishCapsuleNavSave(
            PublishNavCapsuleParams(
                sourcePersisted = "home",
                editNoteId = 1L,
                editorMode = ContentModeValues.NOTE,
                loadedContentMode = ContentModeValues.TODO,
                draft = "converted",
                capsuleType = "blue",
                inputMethod = InputMethodValues.MANUAL,
                todoLines = emptyList(),
                mediaDrafts = emptyList(),
                allowTodoToNoteConversion = false,
            ),
        )
        assertTrue(r.isFailure)
        assertTrue(
            r.exceptionOrNull()?.message?.contains("todo_to_note_confirm_required") == true,
        )
    }
}
