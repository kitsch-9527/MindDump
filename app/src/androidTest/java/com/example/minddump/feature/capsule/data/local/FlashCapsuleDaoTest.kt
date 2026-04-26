package com.example.minddump.feature.capsule.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashCapsuleDaoTest {

    private lateinit var db: MindDumpDatabase
    private lateinit var capsuleDao: FlashCapsuleDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var repoFilesDir: File

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        repoFilesDir = context.filesDir
        db = Room.inMemoryDatabaseBuilder(context, MindDumpDatabase::class.java).build()
        capsuleDao = db.flashCapsuleDao()
        reminderDao = db.reminderDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun observeActiveDesc_sortsByPinnedDescThenUpdatedAtDesc() = runBlocking {
        val base = 1_700_000_000_000L
        val idUnpinned = capsuleDao.insert(
            newCapsuleEntity(
                content = "unpinned_newest",
                createdAt = base,
                updatedAt = base + 30,
                isPinned = false,
            ),
        )
        val idPinnedOld = capsuleDao.insert(
            newCapsuleEntity(
                content = "pinned_older",
                createdAt = base,
                updatedAt = base + 10,
                isPinned = true,
            ),
        )
        val idPinnedNew = capsuleDao.insert(
            newCapsuleEntity(
                content = "pinned_newer",
                createdAt = base,
                updatedAt = base + 20,
                isPinned = true,
            ),
        )
        val active = capsuleDao.observeActiveDesc().first()
        assertEquals(3, active.size)
        assertEquals(
            listOf(idPinnedNew, idPinnedOld, idUnpinned),
            active.map { it.id },
        )
    }

    @Test
    fun setPinned_updatesPinnedStateAndUpdatedAt() {
        val base = 1_700_000_000_000L
        val id = capsuleDao.insert(
            newCapsuleEntity(content = "p", createdAt = base, updatedAt = base, isPinned = false),
        )
        val afterPin = base + 5_000L
        assertEquals(1, capsuleDao.setPinned(id, pinned = true, updatedAt = afterPin))
        val row = capsuleDao.getById(id)!!
        assertTrue(row.isPinned)
        assertEquals(afterPin, row.updatedAt)
        val afterUnpin = base + 8_000L
        assertEquals(1, capsuleDao.setPinned(id, pinned = false, updatedAt = afterUnpin))
        val again = capsuleDao.getById(id)!!
        assertFalse(again.isPinned)
        assertEquals(afterUnpin, again.updatedAt)
    }

    @Test
    fun setFavorite_updatesFavoriteStateAndUpdatedAt() {
        val base = 1_700_000_000_000L
        val id = capsuleDao.insert(
            newCapsuleEntity(
                content = "f",
                createdAt = base,
                updatedAt = base,
                isFavorite = false,
            ),
        )
        val afterFav = base + 4_000L
        assertEquals(1, capsuleDao.setFavorite(id, favorite = true, updatedAt = afterFav))
        val row = capsuleDao.getById(id)!!
        assertTrue(row.isFavorite)
        assertEquals(afterFav, row.updatedAt)
        val afterUnfav = base + 7_000L
        assertEquals(1, capsuleDao.setFavorite(id, favorite = false, updatedAt = afterUnfav))
        val again = capsuleDao.getById(id)!!
        assertFalse(again.isFavorite)
        assertEquals(afterUnfav, again.updatedAt)
    }

    @Test
    fun observeActiveFavoritesDesc_returnsOnlyFavoritesWithPinnedThenUpdatedAtOrder() = runBlocking {
        val base = 1_700_000_000_000L
        val notFavorite = capsuleDao.insert(
            newCapsuleEntity(
                content = "no_star",
                createdAt = base,
                updatedAt = base + 100,
                isPinned = true,
                isFavorite = false,
            ),
        )
        val favUnpinned = capsuleDao.insert(
            newCapsuleEntity(
                content = "fav_late",
                createdAt = base,
                updatedAt = base + 5,
                isPinned = false,
                isFavorite = true,
            ),
        )
        val favPinned = capsuleDao.insert(
            newCapsuleEntity(
                content = "fav_pinned",
                createdAt = base,
                updatedAt = base + 1,
                isPinned = true,
                isFavorite = true,
            ),
        )
        val favs = capsuleDao.observeActiveFavoritesDesc().first()
        assertEquals(2, favs.size)
        assertTrue(favs.none { it.id == notFavorite })
        assertTrue(favs.all { it.isFavorite })
        assertEquals(
            listOf(favPinned, favUnpinned),
            favs.map { it.id },
        )
    }

    @Test
    fun insert_then_getById() {
        val now = 1_700_000_000_000L
        val id = capsuleDao.insert(
            FlashCapsuleEntity(
                id = 0,
                content = "idea",
                capsuleType = CapsuleTypeValues.YELLOW,
                inputMethod = InputMethodValues.MANUAL,
                source = "app",
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        assertTrue(id > 0)
        val row = capsuleDao.getById(id)
        assertNotNull(row)
        assertEquals("idea", row!!.content)
        assertEquals(CapsuleTypeValues.YELLOW, row.capsuleType)
        assertEquals(SyncStatusValues.LOCAL_ONLY, row.syncStatus)
    }

    @Test
    fun softDelete_hidesFromActiveFlow() = runBlocking {
        val now = 1_700_000_000_000L
        val id = capsuleDao.insert(
            FlashCapsuleEntity(
                id = 0,
                content = "x",
                capsuleType = CapsuleTypeValues.BLUE,
                inputMethod = InputMethodValues.VOICE,
                source = "tile",
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        assertEquals(1, capsuleDao.softDelete(id, deletedAt = now + 1, updatedAt = now + 1))
        val active = capsuleDao.observeActiveDesc().first()
        assertTrue(active.none { it.id == id })
        val row = capsuleDao.getById(id)
        assertNotNull(row)
        assertNotNull(row!!.deletedAt)
    }

    @Test
    fun reminder_cascadeDeletesWithCapsule() {
        val now = 1_700_000_000_000L
        val capsuleId = capsuleDao.insert(
            FlashCapsuleEntity(
                id = 0,
                content = "with reminder",
                capsuleType = CapsuleTypeValues.RED,
                inputMethod = InputMethodValues.MANUAL,
                source = "app",
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        val reminderId = reminderDao.insert(
            ReminderEntity(
                id = 0,
                capsuleId = capsuleId,
                remindAtMillis = now + 3_600_000L,
                timezoneId = "UTC",
                status = ReminderStatusValues.ACTIVE,
                createdAt = now,
                updatedAt = now,
            ),
        )
        assertTrue(reminderId > 0)
        assertEquals(1, capsuleDao.deleteById(capsuleId))
        assertNull(reminderDao.getById(reminderId))
    }

    @Test
    fun repository_insertNew_rejectsBlank() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        assertTrue(repo.insertNew("  \n", CapsuleTypeValues.BLUE, InputMethodValues.MANUAL, "app").isFailure)
    }

    @Test
    fun restore_bringsBackToActiveFlow() = runBlocking {
        val now = 1_700_000_000_000L
        val id = capsuleDao.insert(
            FlashCapsuleEntity(
                id = 0,
                content = "restore me",
                capsuleType = CapsuleTypeValues.BLUE,
                inputMethod = InputMethodValues.MANUAL,
                source = "app",
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        capsuleDao.softDelete(id, deletedAt = now + 1, updatedAt = now + 1)
        assertEquals(1, capsuleDao.restore(id, updatedAt = now + 2))
        val active = capsuleDao.observeActiveDesc().first()
        assertEquals(1, active.size)
        assertEquals(id, active.first().id)
    }

    @Test
    fun purge_removesOldSoftDeleted() {
        val now = 1_700_000_000_000L
        val oldId = capsuleDao.insert(
            FlashCapsuleEntity(
                id = 0,
                content = "old trash",
                capsuleType = CapsuleTypeValues.BLUE,
                inputMethod = InputMethodValues.MANUAL,
                source = "app",
                createdAt = now - 86_400_000L * 60,
                updatedAt = now - 86_400_000L * 60,
                deletedAt = now - 86_400_000L * 60,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        assertTrue(oldId > 0)
        val deleted = capsuleDao.purgeSoftDeletedBefore(now - 86_400_000L * 40)
        assertEquals(1, deleted)
        assertNull(capsuleDao.getById(oldId))
    }

    @Test
    fun repository_insertNew_persists() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val before = System.currentTimeMillis()
        val result = repo.insertNew(
            "body",
            CapsuleTypeValues.GREEN,
            InputMethodValues.VOICE,
            "volume_key_long_press",
        )
        assertTrue(result.isSuccess)
        val id = result.getOrThrow()
        val row = capsuleDao.getById(id)!!
        assertEquals("body", row.content)
        assertEquals(CapsuleTypeValues.GREEN, row.capsuleType)
        assertEquals(InputMethodValues.VOICE, row.inputMethod)
        assertTrue(row.createdAt >= before)
        assertEquals(SyncStatusValues.LOCAL_ONLY, row.syncStatus)
        assertEquals(ContentModeValues.NOTE, row.contentMode)
    }

    @Test
    fun repository_insertTodoCapsule_splitsLinesAndCreatesTodoItems() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val result = repo.insertTodoCapsule(
            rawContent = "买牛奶\n  \n交电费\n 给医生打电话 ",
            capsuleType = CapsuleTypeValues.YELLOW,
            inputMethod = InputMethodValues.MANUAL,
            source = "app",
        )
        assertTrue(result.isSuccess)
        val capsuleId = result.getOrThrow()
        val row = capsuleDao.getById(capsuleId)!!
        assertEquals(ContentModeValues.TODO, row.contentMode)
        val todoItems = db.todoItemDao().listByCapsuleIdSync(capsuleId)
        assertEquals(3, todoItems.size)
        assertEquals("买牛奶", todoItems[0].content)
        assertEquals("交电费", todoItems[1].content)
        assertEquals("给医生打电话", todoItems[2].content)
    }

    @Test
    fun repository_convertTodoCapsuleToNote_mergesPlainLinesWithoutCheckboxMarkers() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val result = repo.insertTodoCapsule(
            rawContent = "任务A\n任务B",
            capsuleType = CapsuleTypeValues.GREEN,
            inputMethod = InputMethodValues.MANUAL,
            source = "app",
        )
        val capsuleId = result.getOrThrow()
        val secondItemId = db.todoItemDao().listByCapsuleIdSync(capsuleId)[1].id
        repo.toggleTodoItemDone(secondItemId, true)
        val converted = repo.convertTodoCapsuleToNote(capsuleId, CapsuleTypeValues.BLUE)
        assertTrue(converted.isSuccess)
        val row = capsuleDao.getById(capsuleId)!!
        assertEquals(ContentModeValues.NOTE, row.contentMode)
        assertEquals(CapsuleTypeValues.BLUE, row.capsuleType)
        assertEquals("任务A\n任务B", row.content)
        assertTrue(db.todoItemDao().listByCapsuleIdSync(capsuleId).isEmpty())
    }

    @Test
    fun repository_upsertNoteWithMedia_rewritesTempMarkdownRefsToPersistedIdsAndValidationPasses() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val tempToken = "temp-androidtest-1"
        val markdown = "Intro ![shot](minddump-media://$tempToken) tail"
        val result = repo.upsertNoteWithMedia(
            id = null,
            rawContent = markdown,
            capsuleType = CapsuleTypeValues.YELLOW,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
            items = listOf(
                MediaDraft(
                    tempRef = tempToken,
                    uri = "file:///android_asset/placeholder.png",
                    mimeType = "image/png",
                ),
            ),
        )
        assertTrue(result.isSuccess)
        val capsuleId = result.getOrThrow()
        val row = capsuleDao.getById(capsuleId)!!
        assertFalse(row.content.contains(tempToken))
        val mediaRows = db.capsuleMediaItemDao().listByCapsuleIdSync(capsuleId)
        assertEquals(1, mediaRows.size)
        val persistedId = mediaRows[0].id
        assertTrue(row.content.contains("minddump-media://$persistedId"))
        assertTrue(repo.validateMarkdownMediaReferences(row.content, capsuleId).isSuccess)
    }

    @Test
    fun repository_validateMarkdownMediaReferences_failsWhenTokenIsNotNumericId() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val capsuleId = repo.insertNew(
            "plain note",
            CapsuleTypeValues.GREEN,
            InputMethodValues.MANUAL,
            "androidTest",
        ).getOrThrow()
        val invalid = repo.validateMarkdownMediaReferences(
            "![](minddump-media://not-a-valid-id-token)",
            capsuleId,
        )
        assertTrue(invalid.isFailure)
        assertEquals(
            "invalid_media_reference:not-a-valid-id-token",
            invalid.exceptionOrNull()?.message,
        )
    }

    @Test
    fun repository_validateMarkdownMediaReferences_failsWhenReferencedIdNotInCapsuleMedia() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val capsuleId = repo.insertNew(
            "plain note",
            CapsuleTypeValues.BLUE,
            InputMethodValues.MANUAL,
            "androidTest",
        ).getOrThrow()
        val missing = repo.validateMarkdownMediaReferences(
            "![](minddump-media://999999)",
            capsuleId,
        )
        assertTrue(missing.isFailure)
        assertEquals(
            "missing_media_reference:999999",
            missing.exceptionOrNull()?.message,
        )
    }

    @Test
    fun repository_upsertNoteWithMedia_rollsBackWhenInvalidReferenceDetected() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val beforeCapsules = capsuleDao.observeActiveDesc().first().size
        val result = repo.upsertNoteWithMedia(
            id = null,
            rawContent = "bad ref ![](minddump-media://not-a-valid-id-token)",
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
            items = listOf(
                MediaDraft(
                    tempRef = "temp-rollback-1",
                    uri = "file:///android_asset/placeholder.png",
                    mimeType = "image/png",
                ),
            ),
        )

        assertTrue(result.isFailure)
        assertEquals(
            "invalid_media_reference:not-a-valid-id-token",
            result.exceptionOrNull()?.message,
        )
        val afterCapsules = capsuleDao.observeActiveDesc().first().size
        assertEquals(beforeCapsules, afterCapsules)
    }

    @Test
    fun repository_replaceTodoItems_clearsPersistedMediaRows() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val tempToken = "temp-to-todo-1"
        val capsuleId = repo.upsertNoteWithMedia(
            id = null,
            rawContent = "note ![a](minddump-media://$tempToken)",
            capsuleType = CapsuleTypeValues.GREEN,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
            items = listOf(
                MediaDraft(
                    tempRef = tempToken,
                    uri = "file:///android_asset/placeholder.png",
                    mimeType = "image/png",
                ),
            ),
        ).getOrThrow()
        assertEquals(1, db.capsuleMediaItemDao().listByCapsuleIdSync(capsuleId).size)

        val replace = repo.replaceTodoItems(
            capsuleId = capsuleId,
            lines = listOf(
                com.example.minddump.feature.capsule.data.TodoLineDraft(
                    text = "todo line",
                    isDone = false,
                ),
            ),
            capsuleType = CapsuleTypeValues.ORANGE,
        )

        assertTrue(replace.isSuccess)
        val row = capsuleDao.getById(capsuleId)!!
        assertEquals(ContentModeValues.TODO, row.contentMode)
        assertTrue(db.capsuleMediaItemDao().listByCapsuleIdSync(capsuleId).isEmpty())
    }

    @Test
    fun repository_replaceTodoItems_failsWhenTodoLineContainsMinddumpMediaRef() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val capsuleId = repo.insertNew(
            "plain note",
            CapsuleTypeValues.GREEN,
            InputMethodValues.MANUAL,
            "androidTest",
        ).getOrThrow()
        val result = repo.replaceTodoItems(
            capsuleId = capsuleId,
            lines = listOf(
                TodoLineDraft(
                    text = "buy milk ![ref](minddump-media://42)",
                    isDone = false,
                ),
            ),
            capsuleType = CapsuleTypeValues.ORANGE,
        )
        assertTrue(result.isFailure)
        assertEquals(
            "todo_mode_media_not_supported",
            result.exceptionOrNull()?.message,
        )
        val row = capsuleDao.getById(capsuleId)!!
        assertEquals(ContentModeValues.NOTE, row.contentMode)
    }

    @Test
    fun repository_insertTodoCapsule_lines_failsWhenLineContainsMinddumpMediaRef() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val result = repo.insertTodoCapsule(
            lines = listOf(
                TodoLineDraft(
                    text = "![](minddump-media://1)",
                    isDone = false,
                ),
            ),
            capsuleType = CapsuleTypeValues.ORANGE,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
        )
        assertTrue(result.isFailure)
        assertEquals(
            "todo_mode_media_not_supported",
            result.exceptionOrNull()?.message,
        )
    }

    @Test
    fun repository_upsertNoteWithMedia_updateRollback_keepsPreviousStateWhenValidationFails() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val tempToken = "temp-update-rollback-1"
        val capsuleId = repo.upsertNoteWithMedia(
            id = null,
            rawContent = "ok ![](minddump-media://$tempToken)",
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
            items = listOf(
                MediaDraft(
                    tempRef = tempToken,
                    uri = "file:///android_asset/placeholder.png",
                    mimeType = "image/png",
                ),
            ),
        ).getOrThrow()
        val before = capsuleDao.getById(capsuleId)!!
        val beforeMedia = db.capsuleMediaItemDao().listByCapsuleIdSync(capsuleId)
        assertEquals(1, beforeMedia.size)

        val failed = repo.upsertNoteWithMedia(
            id = capsuleId,
            rawContent = "broken ![](minddump-media://not-a-valid-id-token)",
            capsuleType = CapsuleTypeValues.GREEN,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
            items = listOf(
                MediaDraft(
                    tempRef = "temp-new",
                    uri = "file:///android_asset/another.png",
                    mimeType = "image/png",
                ),
            ),
        )
        assertTrue(failed.isFailure)
        assertEquals(
            "invalid_media_reference:not-a-valid-id-token",
            failed.exceptionOrNull()?.message,
        )

        val after = capsuleDao.getById(capsuleId)!!
        val afterMedia = db.capsuleMediaItemDao().listByCapsuleIdSync(capsuleId)
        assertEquals(before.content, after.content)
        assertEquals(before.capsuleType, after.capsuleType)
        assertEquals(beforeMedia.map { it.id }, afterMedia.map { it.id })
        assertEquals(beforeMedia.map { it.uri }, afterMedia.map { it.uri })
    }

    @Test
    fun repository_replaceMediaItems_failsInTodoModeWithTodoModeMediaNotSupported() = runBlocking {
        val repo = CapsuleRepository(db, capsuleDao, db.todoItemDao(), db.capsuleMediaItemDao(), repoFilesDir)
        val todoCapsuleId = repo.insertTodoCapsule(
            rawContent = "single todo line",
            capsuleType = CapsuleTypeValues.YELLOW,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
        ).getOrThrow()
        val replace = repo.replaceMediaItems(
            todoCapsuleId,
            listOf(
                MediaDraft(
                    uri = "file:///tmp/x.png",
                    mimeType = "image/png",
                ),
            ),
        )
        assertTrue(replace.isFailure)
        assertEquals("todo_mode_media_not_supported", replace.exceptionOrNull()?.message)
    }

    private fun newCapsuleEntity(
        content: String,
        createdAt: Long,
        updatedAt: Long,
        deletedAt: Long? = null,
        isPinned: Boolean = false,
        isFavorite: Boolean = false,
    ): FlashCapsuleEntity =
        FlashCapsuleEntity(
            id = 0,
            content = content,
            capsuleType = CapsuleTypeValues.GREEN,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            noteId = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = ContentModeValues.NOTE,
            isPinned = isPinned,
            isFavorite = isFavorite,
        )
}
