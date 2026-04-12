package com.example.minddump.feature.capsule.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashCapsuleDaoTest {

    private lateinit var db: MindDumpDatabase
    private lateinit var capsuleDao: FlashCapsuleDao
    private lateinit var reminderDao: ReminderDao

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, MindDumpDatabase::class.java).build()
        capsuleDao = db.flashCapsuleDao()
        reminderDao = db.reminderDao()
    }

    @After
    fun tearDown() {
        db.close()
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
        val repo = CapsuleRepository(capsuleDao, db.todoItemDao())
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
        val repo = CapsuleRepository(capsuleDao, db.todoItemDao())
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
        val repo = CapsuleRepository(capsuleDao, db.todoItemDao())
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
        val repo = CapsuleRepository(capsuleDao, db.todoItemDao())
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
}
