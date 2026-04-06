package com.example.minddump.feature.flashnote.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashNoteDaoTest {

    private lateinit var db: MindDumpDatabase
    private lateinit var dao: FlashNoteDao

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, MindDumpDatabase::class.java).build()
        dao = db.flashNoteDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insert_then_getById() {
        val now = 1_700_000_000_000L
        val id = dao.insert(
            FlashNoteEntity(0, "hello", "tile", now, now)
        )
        assertTrue(id > 0)
        val row = dao.getById(id)
        assertNotNull(row)
        assertEquals("hello", row!!.content)
        assertEquals("tile", row.source)
    }

    @Test
    fun update_changesContentAndUpdatedAt() {
        val t0 = 1_700_000_000_000L
        val id = dao.insert(FlashNoteEntity(0, "a", "manual", t0, t0))
        val t1 = t0 + 60_000L
        val rows = dao.update(
            FlashNoteEntity(id, "b", "manual", t0, t1)
        )
        assertEquals(1, rows)
        val row = dao.getById(id)
        assertEquals("b", row!!.content)
        assertEquals(t1, row.updatedAt)
    }

    @Test
    fun repository_insertNew_rejectsBlank() = runBlocking {
        val repo = FlashNoteRepository(dao)
        assertTrue(repo.insertNew("  \n", "volume_key_long_press").isFailure)
    }

    @Test
    fun repository_insertNew_persistsSourceAndTimestamps() = runBlocking {
        val repo = FlashNoteRepository(dao)
        val before = System.currentTimeMillis()
        val result = repo.insertNew("body", "volume_key_long_press")
        assertTrue(result.isSuccess)
        val id = result.getOrThrow()
        val row = dao.getById(id)!!
        assertEquals("body", row.content)
        assertEquals("volume_key_long_press", row.source)
        assertTrue(row.createdAt >= before)
        assertEquals(row.createdAt, row.updatedAt)
    }
}
