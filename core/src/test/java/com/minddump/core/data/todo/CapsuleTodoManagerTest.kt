package com.minddump.core.data.todo

import com.minddump.core.data.CapsuleNotFoundException
import com.minddump.core.data.EmptyTodoItemsException
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TodoProgressRow
import com.minddump.core.domain.TodoItem
import com.minddump.core.domain.TodoProgress
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeFlashCapsuleDao : FlashCapsuleDao {
    val entities = ConcurrentHashMap<String, FlashCapsuleEntity>()

    override fun insert(entity: FlashCapsuleEntity): Long { entities[entity.id] = entity; return 1L }
    override fun update(entity: FlashCapsuleEntity): Int = if (entities.containsKey(entity.id)) { entities[entity.id] = entity; 1 } else 0
    override fun getById(id: String): FlashCapsuleEntity? = entities[id]
    override fun updateSyncStatusById(id: String, syncStatus: String): Int { entities[id]?.let { entities[id] = it.copy(syncStatus = syncStatus) }; return if (entities.containsKey(id)) 1 else 0 }
    override fun updateSyncStatusByIdIfUpdatedAt(id: String, syncStatus: String, expectedUpdatedAt: Long): Int = 0
    override fun observeActiveDesc(): Flow<List<FlashCapsuleEntity>> = flowOf(entities.values.toList())
    override fun observeActiveFavoritesDesc(): Flow<List<FlashCapsuleEntity>> = flowOf(emptyList())
    override fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>> = flowOf(emptyList())
    override fun restore(id: String, updatedAt: Long): Int = 0
    override fun purgeSoftDeletedBefore(cutoffMillis: Long): Int = 0
    override fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<String> = emptyList()
    override fun softDelete(id: String, deletedAt: Long, updatedAt: Long): Int = 0
    override fun deleteById(id: String): Int = if (entities.containsKey(id)) { entities.remove(id); 1 } else 0
    override fun updateVoiceRecordingPath(id: String, path: String?, updatedAt: Long): Int = 0
    override fun setPinned(id: String, pinned: Boolean, updatedAt: Long): Int = 0
    override fun setFavorite(id: String, favorite: Boolean, updatedAt: Long): Int = 0
    override fun listPendingPushNotes(noteMode: String, pendingStatuses: List<String>): List<FlashCapsuleEntity> = emptyList()
    override fun updateAttributionSource(id: String, source: String?): Int = 0
}

private class FakeTodoItemDao : TodoItemDao {
    val entities = ConcurrentHashMap<Long, TodoItemEntity>()
    private var nextId = 1L

    override fun observeByCapsuleId(capsuleId: String): Flow<List<TodoItemEntity>> =
        flowOf(entities.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder })

    override fun listByCapsuleIdSync(capsuleId: String): List<TodoItemEntity> =
        entities.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun insertAll(items: List<TodoItemEntity>) {
        for (entity in items) {
            val id = nextId++; entities[id] = entity.copy(id = id)
        }
    }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val idsToRemove = entities.values.filter { it.capsuleId == capsuleId }.map { it.id }
        idsToRemove.forEach(entities::remove)
        return idsToRemove.size
    }

    override fun countByCapsuleId(capsuleId: String): Int =
        entities.values.count { it.capsuleId == capsuleId }

    override fun countDoneByCapsuleId(capsuleId: String): Int =
        entities.values.count { it.capsuleId == capsuleId && it.isDone }

    override fun updateDone(id: Long, isDone: Boolean, doneAt: Long?, updatedAt: Long): Int =
        if (entities.containsKey(id)) { entities[id] = entities[id]!!.copy(isDone = isDone, doneAt = doneAt); 1 } else 0

    override fun observeTodoProgressAll(): Flow<List<TodoProgressRow>> =
        flowOf(
            entities.values.groupBy { it.capsuleId }.map { (cid, items) ->
                TodoProgressRow(capsuleId = cid, totalCount = items.size, completedCount = items.count { it.isDone })
            },
        )

    override fun observeTodoItemsForActiveTodoCapsules(): Flow<List<TodoItemEntity>> =
        flowOf(entities.values.toList())
}

class CapsuleTodoManagerTest {

    private lateinit var capsuleDao: FakeFlashCapsuleDao
    private lateinit var todoItemDao: FakeTodoItemDao
    private lateinit var manager: CapsuleTodoManager

    @Before
    fun setup() {
        capsuleDao = FakeFlashCapsuleDao()
        todoItemDao = FakeTodoItemDao()
        manager = CapsuleTodoManager(
            todoItemDao = todoItemDao,
            capsuleDao = capsuleDao,
        )
    }

    @After
    fun teardown() {
    }

    private fun insertTodoCapsule(
        id: String = "todo_1",
        content: String = "task 1\ntask 2",
    ): FlashCapsuleEntity {
        val entity = FlashCapsuleEntity(
            id = id,
            content = content,
            capsuleType = CapsuleType.TODO.name,
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = 1000L,
            updatedAt = 1000L,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = ContentModeValues.TODO,
        )
        capsuleDao.insert(entity)
        todoItemDao.insertAll(listOf(
            TodoItemEntity(capsuleId = id, content = "task 1", sortOrder = 0, isDone = false, doneAt = null, createdAt = 1000L, updatedAt = 1000L),
            TodoItemEntity(capsuleId = id, content = "task 2", sortOrder = 1, isDone = true, doneAt = 1001L, createdAt = 1000L, updatedAt = 1000L),
        ))
        return entity
    }

    // ---------------------------------------------------------------
    // observeTodoItems
    // ---------------------------------------------------------------

    @Test
    fun `observeTodoItems emits items for capsule`() = runTest {
        insertTodoCapsule()
        val items = manager.observeTodoItems("todo_1").first()
        assertEquals(2, items.size)
        assertEquals("task 1", items[0].content)
        assertEquals("task 2", items[1].content)
    }

    @Test
    fun `observeTodoItems emits empty for unknown capsule`() = runTest {
        val items = manager.observeTodoItems("unknown").first()
        assertTrue(items.isEmpty())
    }

    // ---------------------------------------------------------------
    // listTodoItemsSync
    // ---------------------------------------------------------------

    @Test
    fun `listTodoItemsSync returns items for capsule`() = runTest {
        insertTodoCapsule()
        val items = manager.listTodoItemsSync("todo_1")
        assertEquals(2, items.size)
    }

    // ---------------------------------------------------------------
    // replaceTodoItems
    // ---------------------------------------------------------------

    @Test
    fun `replaceTodoItems succeeds with valid lines`() = runTest {
        insertTodoCapsule()
        val lines = listOf(TodoLineDraft(text = "new task 1", isDone = false), TodoLineDraft(text = "new task 2", isDone = true))
        val result = manager.replaceTodoItems("todo_1", lines, CapsuleType.TODO.name)
        assertTrue(result.isSuccess)

        val items = todoItemDao.listByCapsuleIdSync("todo_1")
        assertEquals(2, items.size)
        assertEquals("new task 1", items[0].content)
        assertEquals("new task 2", items[1].content)
        assertEquals(false, items[0].isDone)
        assertEquals(true, items[1].isDone)
    }

    @Test
    fun `replaceTodoItems fails with empty lines`() = runTest {
        val result = manager.replaceTodoItems("todo_1", emptyList(), CapsuleType.TODO.name)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyTodoItemsException)
    }

    @Test
    fun `replaceTodoItems fails with media markdown ref`() = runTest {
        insertTodoCapsule()
        val lines = listOf(TodoLineDraft(text = "![image](minddump-media://abc)", isDone = false))
        val result = manager.replaceTodoItems("todo_1", lines, CapsuleType.TODO.name)
        assertTrue(result.isFailure)
    }

    @Test
    fun `replaceTodoItems fails with invalid capsule type`() = runTest {
        insertTodoCapsule()
        val lines = listOf(TodoLineDraft(text = "task", isDone = false))
        val result = manager.replaceTodoItems("todo_1", lines, "INVALID")
        assertTrue(result.isFailure)
    }

    @Test
    fun `replaceTodoItems fails for non-existent capsule`() = runTest {
        val lines = listOf(TodoLineDraft(text = "task", isDone = false))
        val result = manager.replaceTodoItems("unknown", lines, CapsuleType.TODO.name)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CapsuleNotFoundException)
    }

    // ---------------------------------------------------------------
    // toggleTodoItemDone
    // ---------------------------------------------------------------

    @Test
    fun `toggleTodoItemDone marks item done`() = runTest {
        insertTodoCapsule()
        val item = todoItemDao.listByCapsuleIdSync("todo_1").first { it.sortOrder == 0 }
        val result = manager.toggleTodoItemDone(item.id, true)
        assertTrue(result.isSuccess)
        val updated = todoItemDao.entities[item.id]!!
        assertTrue(updated.isDone)
        assertNotNull(updated.doneAt)
    }

    @Test
    fun `toggleTodoItemDone marks item undone`() = runTest {
        insertTodoCapsule()
        val item = todoItemDao.listByCapsuleIdSync("todo_1").first { it.sortOrder == 1 }
        assertTrue(item.isDone)
        val result = manager.toggleTodoItemDone(item.id, false)
        assertTrue(result.isSuccess)
        assertFalse(todoItemDao.entities[item.id]!!.isDone)
    }

    @Test
    fun `toggleTodoItemDone fails for non-existent item`() = runTest {
        val result = manager.toggleTodoItemDone(999L, true)
        assertTrue(result.isFailure)
    }

    // ---------------------------------------------------------------
    // observeTodoProgress
    // ---------------------------------------------------------------

    @Test
    fun `observeTodoProgress returns progress for capsule`() = runTest {
        insertTodoCapsule()
        val progress = manager.observeTodoProgress("todo_1").first()
        assertEquals(2, progress.totalCount)
        assertEquals(1, progress.completedCount)
    }

    @Test
    fun `observeTodoProgress returns zero for empty capsule`() = runTest {
        val progress = manager.observeTodoProgress("empty").first()
        assertEquals(0, progress.totalCount)
        assertEquals(0, progress.completedCount)
    }

    // ---------------------------------------------------------------
    // observeTodoProgressAll
    // ---------------------------------------------------------------

    @Test
    fun `observeTodoProgressAll returns progress for all capsules`() = runTest {
        insertTodoCapsule("c1")
        insertTodoCapsule("c2")
        val progress = manager.observeTodoProgressAll().first()
        assertEquals(2, progress.size)
        assertEquals(TodoProgress(2, 1), progress["c1"])
        assertEquals(TodoProgress(2, 1), progress["c2"])
    }

    // ---------------------------------------------------------------
    // convertTodoCapsuleToNote
    // ---------------------------------------------------------------

    @Test
    fun `convertTodoCapsuleToNote converts capsule to NOTE mode`() = runTest {
        insertTodoCapsule()
        val result = manager.convertTodoCapsuleToNote("todo_1", CapsuleType.FLASH.name)
        assertTrue(result.isSuccess)

        val entity = capsuleDao.getById("todo_1")!!
        assertEquals(ContentModeValues.NOTE, entity.contentMode)
        assertEquals(CapsuleType.FLASH.name, entity.capsuleType)
        assertEquals("task 1\ntask 2", entity.content)

        val todoItems = todoItemDao.listByCapsuleIdSync("todo_1")
        assertTrue("Todo items should be deleted after conversion", todoItems.isEmpty())
    }

    @Test
    fun `convertTodoCapsuleToNote fails for non-existent capsule`() = runTest {
        val result = manager.convertTodoCapsuleToNote("unknown", CapsuleType.FLASH.name)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CapsuleNotFoundException)
    }

    @Test
    fun `convertTodoCapsuleToNote fails for invalid capsule type`() = runTest {
        insertTodoCapsule()
        val result = manager.convertTodoCapsuleToNote("todo_1", "INVALID")
        assertTrue(result.isFailure)
    }

    @Test
    fun `convertTodoCapsuleToNote fails for ALL capsule type`() = runTest {
        insertTodoCapsule()
        val result = manager.convertTodoCapsuleToNote("todo_1", CapsuleType.ALL)
        assertTrue(result.isFailure)
    }
}
