package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.SyncStatusValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.domain.CapsuleMediaItem
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadDraftUseCaseTest {

    private class FakeGateway(
        private val capsule: FlashCapsule?,
        private val todos: List<TodoItem> = emptyList(),
        private val media: List<CapsuleMediaItem> = emptyList(),
    ) : CapsuleNoteGateway {
        override suspend fun getById(id: Long): FlashCapsule? = capsule?.takeIf { it.id == id }

        override suspend fun listTodoItemsSync(capsuleId: Long): List<TodoItem> = todos

        override suspend fun listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem> = media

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

        override suspend fun deleteHardById(id: Long) = error("unused")
    }

    @Test
    fun execute_returns_bundle_when_capsule_exists() = runBlocking {
        val c = FlashCapsule(
            id = 7L,
            content = "hi",
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = "home_list",
            createdAt = 1L,
            updatedAt = 1L,
            deletedAt = null,
            noteId = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = ContentModeValues.NOTE,
        )
        val gw = FakeGateway(capsule = c, media = emptyList())
        val result = LoadDraftUseCase(gw).execute(7L)
        assertTrue(result.isSuccess)
        assertEquals(c, result.getOrNull()!!.capsule)
    }

    @Test
    fun execute_fails_when_missing() = runBlocking {
        val gw = FakeGateway(capsule = null)
        val result = LoadDraftUseCase(gw).execute(99L)
        assertTrue(result.isFailure)
    }
}
