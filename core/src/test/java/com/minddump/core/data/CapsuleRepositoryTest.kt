package com.minddump.core.data

import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.local.CapsuleActiveMediaRow
import com.minddump.core.data.local.CapsuleFirstMediaRow
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TodoProgressRow
import com.minddump.core.data.media.CapsuleMediaManager
import com.minddump.core.data.sync.CapsuleSyncHelper
import com.minddump.core.data.todo.CapsuleTodoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------
// Fake DAO implementations (in-memory, no Room or Android deps)
// ---------------------------------------------------------------

private class FakeFlashCapsuleDao : FlashCapsuleDao {
    val entities = ConcurrentHashMap<String, FlashCapsuleEntity>()

    override fun insert(entity: FlashCapsuleEntity): Long {
        entities[entity.id] = entity
        return 1L
    }

    override fun update(entity: FlashCapsuleEntity): Int {
        return if (entities.containsKey(entity.id)) {
            entities[entity.id] = entity
            1
        } else {
            0
        }
    }

    override fun getById(id: String): FlashCapsuleEntity? = entities[id]

    override fun updateSyncStatusById(id: String, syncStatus: String): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(syncStatus = syncStatus)
        return 1
    }

    override fun updateSyncStatusByIdIfUpdatedAt(
        id: String,
        syncStatus: String,
        expectedUpdatedAt: Long,
    ): Int {
        val e = entities[id] ?: return 0
        if (e.updatedAt != expectedUpdatedAt) return 0
        entities[id] = e.copy(syncStatus = syncStatus)
        return 1
    }

    override fun observeActiveDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt == null }.sortedWith(compareByDescending<FlashCapsuleEntity> { it.isPinned }.thenByDescending { it.createdAt }))

    override fun observeActiveFavoritesDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt == null && it.isFavorite }.sortedByDescending { it.updatedAt })

    override fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt != null }.sortedByDescending { it.deletedAt })

    override fun restore(id: String, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        if (e.deletedAt == null) return 0
        entities[id] = e.copy(deletedAt = null, updatedAt = updatedAt)
        return 1
    }

    override fun purgeSoftDeletedBefore(cutoffMillis: Long): Int {
        val ids = entities.values.filter { it.deletedAt != null && it.deletedAt!! < cutoffMillis }.map { it.id }
        ids.forEach { entities.remove(it) }
        return ids.size
    }

    override fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<String> =
        entities.values.filter { it.deletedAt != null && it.deletedAt!! < cutoffMillis }.map { it.id }

    override fun softDelete(id: String, deletedAt: Long, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        if (e.deletedAt != null) return 0
        entities[id] = e.copy(deletedAt = deletedAt, updatedAt = updatedAt)
        return 1
    }

    override fun deleteById(id: String): Int = if (entities.remove(id) != null) 1 else 0

    override fun updateVoiceRecordingPath(id: String, path: String?, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(voiceRecordingPath = path, updatedAt = updatedAt)
        return 1
    }

    override fun setPinned(id: String, pinned: Boolean, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(isPinned = pinned, updatedAt = updatedAt)
        return 1
    }

    override fun setFavorite(id: String, favorite: Boolean, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(isFavorite = favorite, updatedAt = updatedAt)
        return 1
    }

    override fun listPendingPushNotes(noteMode: String, pendingStatuses: List<String>): List<FlashCapsuleEntity> =
        entities.values.filter { it.contentMode == noteMode && it.syncStatus in pendingStatuses }
            .sortedBy { it.updatedAt }

    override fun updateAttributionSource(id: String, source: String?): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(attributionSource = source)
        return 1
    }
}

private class FakeTodoItemDao : TodoItemDao {
    private val items = ConcurrentHashMap<Long, TodoItemEntity>()
    private var nextId = 1L

    override fun insertAll(items: List<TodoItemEntity>) {
        for (item in items) {
            val id = nextId++
            this.items[id] = item.copy(id = id)
        }
    }

    override fun observeByCapsuleId(capsuleId: String): Flow<List<TodoItemEntity>> =
        flowOf(items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder })

    override fun listByCapsuleIdSync(capsuleId: String): List<TodoItemEntity> =
        items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun observeTodoItemsForActiveTodoCapsules(): Flow<List<TodoItemEntity>> =
        flowOf(items.values.toList())

    override fun updateDone(id: Long, isDone: Boolean, doneAt: Long?, updatedAt: Long): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(isDone = isDone, doneAt = doneAt, updatedAt = updatedAt)
        return 1
    }

    override fun countByCapsuleId(capsuleId: String): Int =
        items.values.count { it.capsuleId == capsuleId }

    override fun countDoneByCapsuleId(capsuleId: String): Int =
        items.values.count { it.capsuleId == capsuleId && it.isDone }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = items.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { items.remove(it) }
        return ids.size
    }

    override fun observeTodoProgressAll(): Flow<List<TodoProgressRow>> = flowOf(emptyList())
}

private class FakeCapsuleMediaItemDao : CapsuleMediaItemDao {
    private val items = ConcurrentHashMap<Long, CapsuleMediaItemEntity>()
    private var nextId = 1L

    override fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleMediaItemEntity>> =
        flowOf(items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder })

    override fun listByCapsuleIdSync(capsuleId: String): List<CapsuleMediaItemEntity> =
        items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun getById(id: Long): CapsuleMediaItemEntity? = items[id]

    override fun countByUri(uri: String): Int = items.values.count { it.uri == uri }

    override fun insertAll(items: List<CapsuleMediaItemEntity>): List<Long> {
        return items.map { item ->
            val id = nextId++
            this.items[id] = item.copy(id = id)
            id
        }
    }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = items.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { items.remove(it) }
        return ids.size
    }

    override fun deleteById(id: Long): Int = if (items.remove(id) != null) 1 else 0

    override fun updateRemotePathWithTimestamp(id: Long, remotePath: String, updatedAt: Long): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(remotePath = remotePath, updatedAt = updatedAt)
        return 1
    }

    override fun updateRemotePath(id: Long, remotePath: String): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(remotePath = remotePath)
        return 1
    }

    override fun listAllWithRemotePath(): List<CapsuleMediaItemEntity> =
        items.values.filter { it.remotePath != null }

    override fun getByRemotePath(capsuleId: String, remotePath: String): CapsuleMediaItemEntity? =
        items.values.find { it.capsuleId == capsuleId && it.remotePath == remotePath }

    override fun updateDownloadedMedia(
        id: Long,
        uri: String,
        mimeType: String,
        width: Int?,
        height: Int?,
        sizeBytes: Long?,
        updatedAt: Long,
    ): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(
            uri = uri,
            mimeType = mimeType,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            updatedAt = updatedAt,
        )
        return 1
    }

    override fun observeFirstMediaForActiveCapsules(): Flow<List<CapsuleFirstMediaRow>> =
        flowOf(emptyList())

    override fun observeMediaForActiveCapsules(): Flow<List<CapsuleActiveMediaRow>> =
        flowOf(emptyList())
}

private class FakePendingRemoteDeletionDao : PendingRemoteDeletionDao {
    private val items = ConcurrentHashMap<Long, PendingRemoteDeletionEntity>()
    private var nextId = 1L

    override fun listAll(): List<PendingRemoteDeletionEntity> =
        items.values.toList().sortedBy { it.createdAt }

    override fun insert(entity: PendingRemoteDeletionEntity): Long {
        val id = nextId++
        items[id] = entity.copy(id = id)
        return id
    }

    override fun deleteById(id: Long): Int = if (items.remove(id) != null) 1 else 0
}

// ---------------------------------------------------------------
// Tests
// ---------------------------------------------------------------

class CapsuleRepositoryTest {

    private lateinit var capsuleDao: FakeFlashCapsuleDao
    private lateinit var todoItemDao: FakeTodoItemDao
    private lateinit var mediaItemDao: FakeCapsuleMediaItemDao
    private lateinit var pendingRemoteDeletionDao: FakePendingRemoteDeletionDao
    private lateinit var appFilesDir: File
    private lateinit var jotBlockBuilder: JotBlockBuilder
    private lateinit var capsuleMediaManager: CapsuleMediaManager
    private lateinit var capsuleSyncHelper: CapsuleSyncHelper
    private lateinit var capsuleTodoManager: CapsuleTodoManager
    private lateinit var repository: CapsuleRepository

    @Before
    fun setup() {
        capsuleDao = FakeFlashCapsuleDao()
        todoItemDao = FakeTodoItemDao()
        mediaItemDao = FakeCapsuleMediaItemDao()
        pendingRemoteDeletionDao = FakePendingRemoteDeletionDao()
        appFilesDir = File(System.getProperty("java.io.tmpdir"), "md_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        jotBlockBuilder = JotBlockBuilder()
        capsuleMediaManager = CapsuleMediaManager(
            capsuleDao = capsuleDao,
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
            jotBlockBuilder = jotBlockBuilder,
        )
        capsuleSyncHelper = CapsuleSyncHelper(
            capsuleDao = capsuleDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        )
        capsuleTodoManager = CapsuleTodoManager(
            todoItemDao = todoItemDao,
            capsuleDao = capsuleDao,
        )
        repository = CapsuleRepository(
            capsuleDao = capsuleDao,
            todoItemDao = todoItemDao,
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
            jotBlockBuilder = jotBlockBuilder,
            capsuleMediaManager = capsuleMediaManager,
            capsuleSyncHelper = capsuleSyncHelper,
            capsuleTodoManager = capsuleTodoManager,
        )
    }

    @After
    fun teardown() {
        appFilesDir.deleteRecursively()
    }

    // ---------------------------------------------------------------
    // insertNew
    // ---------------------------------------------------------------

    @Test
    fun `insertNew with valid content returns success`() = runTest {
        val result = repository.insertNew(
            rawContent = "Test capsule content",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test_source",
        )

        assertTrue("insertNew should succeed", result.isSuccess)

        val capsuleId = result.getOrThrow()
        assertTrue("capsule ID should not be empty", capsuleId.isNotEmpty())

        val entity = capsuleDao.getById(capsuleId)
        assertNotNull("entity should be stored in DAO", entity)
        assertEquals("Test capsule content", entity!!.content)
        assertEquals(CapsuleType.FLASH.name, entity.capsuleType)
        assertEquals(InputMethodValues.MANUAL, entity.inputMethod)
        assertEquals("test_source", entity.triggerSource)
        assertEquals(SyncStatusValues.LOCAL_ONLY, entity.syncStatus)
        assertEquals(ContentModeValues.NOTE, entity.contentMode)
        assertNull("deletedAt should be null", entity.deletedAt)
    }

    @Test
    fun `insertNew with empty content returns failure`() = runTest {
        val result = repository.insertNew(
            rawContent = "   \t  \n  ",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue("insertNew should fail with empty content", result.isFailure)
        assertTrue(
            "exception should be EmptyCapsuleContentException",
            result.exceptionOrNull() is EmptyCapsuleContentException,
        )
        assertTrue("no entities should be stored for empty content", capsuleDao.entities.isEmpty())
    }

    @Test
    fun `insertNew with invalid capsuleType returns failure`() = runTest {
        val result = repository.insertNew(
            rawContent = "Valid content",
            capsuleType = "INVALID_TYPE",
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue("insertNew should fail with invalid capsule type", result.isFailure)
        assertTrue("exception should be IllegalArgumentException", result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("unknown_capsule_type:INVALID_TYPE", result.exceptionOrNull()?.message)
    }

    @Test
    fun `insertNew with invalid inputMethod returns failure`() = runTest {
        val result = repository.insertNew(
            rawContent = "Valid content",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = "invalid_method",
            source = "test",
        )

        assertTrue("insertNew should fail with invalid input method", result.isFailure)
        assertTrue("exception should be IllegalArgumentException", result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("unknown_input_method:invalid_method", result.exceptionOrNull()?.message)
    }

    // ---------------------------------------------------------------
    // updateExisting
    // ---------------------------------------------------------------

    @Test
    fun `updateExisting with valid id and content succeeds`() = runTest {
        val id = repository.insertNew(
            rawContent = "Original content",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        val result = repository.updateExisting(
            id = id,
            rawContent = "Updated content",
            capsuleType = CapsuleType.IMPORTANT.name,
        )

        assertTrue("updateExisting should succeed", result.isSuccess)

        val entity = capsuleDao.getById(id)
        assertNotNull(entity)
        assertEquals("Updated content", entity!!.content)
        assertEquals(CapsuleType.IMPORTANT.name, entity.capsuleType)
    }

    @Test
    fun `updateExisting with non-existent id returns failure`() = runTest {
        val result = repository.updateExisting(
            id = "non_existent_id",
            rawContent = "Content",
            capsuleType = CapsuleType.FLASH.name,
        )

        assertTrue("updateExisting should fail for non-existent id", result.isFailure)
        assertTrue("exception should be CapsuleNotFoundException", result.exceptionOrNull() is CapsuleNotFoundException)
        assertEquals("capsule_not_found:non_existent_id", result.exceptionOrNull()?.message)
    }

    @Test
    fun `updateExisting with empty content returns failure`() = runTest {
        val id = repository.insertNew(
            rawContent = "Original",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        val result = repository.updateExisting(
            id = id,
            rawContent = "   ",
            capsuleType = CapsuleType.FLASH.name,
        )

        assertTrue("updateExisting should fail with empty content", result.isFailure)
        assertTrue("exception should be EmptyCapsuleContentException", result.exceptionOrNull() is EmptyCapsuleContentException)
    }

    // ---------------------------------------------------------------
    // softDeleteById
    // ---------------------------------------------------------------

    @Test
    fun `softDeleteById with existing capsule sets deletedAt`() = runTest {
        val id = repository.insertNew(
            rawContent = "To delete",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        val result = repository.softDeleteById(id)

        assertTrue("softDeleteById should succeed", result.isSuccess)

        val entity = capsuleDao.getById(id)
        assertNotNull("entity should still exist", entity)
        assertNotNull("deletedAt should be set after soft delete", entity!!.deletedAt)
    }

    @Test
    fun `softDeleteById with non-existent id returns failure`() = runTest {
        val result = repository.softDeleteById("non_existent")

        assertTrue("softDeleteById should fail for non-existent id", result.isFailure)
        assertTrue("exception should be CapsuleNotFoundException", result.exceptionOrNull() is CapsuleNotFoundException)
    }

    // ---------------------------------------------------------------
    // restoreById
    // ---------------------------------------------------------------

    @Test
    fun `restoreById with soft-deleted capsule clears deletedAt`() = runTest {
        val id = repository.insertNew(
            rawContent = "To restore",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        // Soft delete first
        repository.softDeleteById(id)
        assertNotNull("deletedAt should be set after soft delete", capsuleDao.getById(id)!!.deletedAt)

        val result = repository.restoreById(id)

        assertTrue("restoreById should succeed", result.isSuccess)

        val entity = capsuleDao.getById(id)
        assertNotNull("entity should still exist", entity)
        assertNull("deletedAt should be null after restore", entity!!.deletedAt)
    }

    @Test
    fun `restoreById with non-existent id returns failure`() = runTest {
        val result = repository.restoreById("non_existent")

        assertTrue("restoreById should fail for non-existent id", result.isFailure)
        assertTrue("exception should be CapsuleNotFoundException", result.exceptionOrNull() is CapsuleNotFoundException)
    }

    // ---------------------------------------------------------------
    // insertTodoCapsule
    // ---------------------------------------------------------------

    @Test
    fun `insertTodoCapsule with multi-line content creates todo items`() = runTest {
        val result = repository.insertTodoCapsule(
            rawContent = "Task A\nTask B\nTask C",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue("insertTodoCapsule should succeed", result.isSuccess)
        val capsuleId = result.getOrThrow()

        val entity = capsuleDao.getById(capsuleId)
        assertNotNull(entity)
        assertEquals(ContentModeValues.TODO, entity!!.contentMode)

        val todos = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertEquals(3, todos.size)
        assertEquals("Task A", todos[0].content)
        assertEquals("Task B", todos[1].content)
        assertEquals("Task C", todos[2].content)
        assertFalse("all items should be not done", todos.any { it.isDone })
        assertEquals(0, todos[0].sortOrder)
        assertEquals(1, todos[1].sortOrder)
        assertEquals(2, todos[2].sortOrder)
    }

    @Test
    fun `insertTodoCapsule with blank lines filters empty lines`() = runTest {
        val result = repository.insertTodoCapsule(
            rawContent = "Task A\n\n  \nTask B",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue(result.isSuccess)
        val capsuleId = result.getOrThrow()
        val todos = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertEquals(2, todos.size)
        assertEquals("Task A", todos[0].content)
        assertEquals("Task B", todos[1].content)
    }

    @Test
    fun `insertTodoCapsule with media markdown ref throws`() = runTest {
        val result = repository.insertTodoCapsule(
            rawContent = "Normal task\n![](minddump-media://image.jpg)\nLast task",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue("should fail with media ref", result.isFailure)
        assertTrue("exception should be IllegalStateException", result.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `insertTodoCapsule with wikilink media ref throws`() = runTest {
        val result = repository.insertTodoCapsule(
            rawContent = "Normal task\n![[attachments/file.pdf]]\nLast task",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue("should fail with wikilink ref", result.isFailure)
        assertTrue("exception should be IllegalStateException", result.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `insertTodoCapsule with empty content throws EmptyTodoItemsException`() = runTest {
        val result = repository.insertTodoCapsule(
            rawContent = "   \n  \n  ",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyTodoItemsException)
    }

    @Test
    fun `insertTodoCapsule with pre-parsed lines creates correctly`() = runTest {
        val result = repository.insertTodoCapsule(
            lines = listOf(
                TodoLineDraft(text = "Done task", isDone = true),
                TodoLineDraft(text = "Pending task", isDone = false),
            ),
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue(result.isSuccess)
        val capsuleId = result.getOrThrow()

        val entity = capsuleDao.getById(capsuleId)
        assertNotNull(entity)
        assertEquals(ContentModeValues.TODO, entity!!.contentMode)

        val todos = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertEquals(2, todos.size)
        assertEquals("Done task", todos[0].content)
        assertTrue("done task should be isDone=true", todos[0].isDone)
        assertEquals("Pending task", todos[1].content)
        assertFalse("pending task should be isDone=false", todos[1].isDone)
    }

    @Test
    fun `insertTodoCapsule with pre-parsed empty lines throws EmptyTodoItemsException`() = runTest {
        val result = repository.insertTodoCapsule(
            lines = listOf(
                TodoLineDraft(text = "  ", isDone = false),
                TodoLineDraft(text = "", isDone = false),
            ),
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EmptyTodoItemsException)
    }

    // ---------------------------------------------------------------
    // observeActiveDesc — filtering and sort
    // ---------------------------------------------------------------

    @Test
    fun `observeActiveDesc excludes soft-deleted capsules`() = runTest {
        val id1 = repository.insertNew(rawContent = "Active", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()
        val id2 = repository.insertNew(rawContent = "To delete", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()
        repository.softDeleteById(id2)

        val active = repository.observeActiveDesc().first()

        assertEquals(1, active.size)
        assertEquals(id1, active[0].id)
    }

    @Test
    fun `observeActiveDesc returns pinned first then by createdAt desc`() = runTest {
        val now = System.currentTimeMillis()
        // Insert with controlled createdAt by directly writing to DAO
        val idOldPinned = "pinned_old"
        val idRecent = "recent"
        val idOld = "old"

        capsuleDao.insert(FlashCapsuleEntity(id = idOldPinned, content = "Old pinned", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, triggerSource = "test", createdAt = now - 100_000, updatedAt = now - 100_000, deletedAt = null, syncStatus = SyncStatusValues.LOCAL_ONLY, contentMode = ContentModeValues.NOTE, isPinned = true))
        capsuleDao.insert(FlashCapsuleEntity(id = idRecent, content = "Recent", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, triggerSource = "test", createdAt = now, updatedAt = now, deletedAt = null, syncStatus = SyncStatusValues.LOCAL_ONLY, contentMode = ContentModeValues.NOTE, isPinned = false))
        capsuleDao.insert(FlashCapsuleEntity(id = idOld, content = "Old", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, triggerSource = "test", createdAt = now - 200_000, updatedAt = now - 200_000, deletedAt = null, syncStatus = SyncStatusValues.LOCAL_ONLY, contentMode = ContentModeValues.NOTE, isPinned = false))

        val active = repository.observeActiveDesc().first()

        assertEquals(3, active.size)
        assertEquals("pinned should be first", idOldPinned, active[0].id)
        assertEquals("recent should be second", idRecent, active[1].id)
        assertEquals("old should be last", idOld, active[2].id)
    }

    // ---------------------------------------------------------------
    // updateExisting — syncStatus escalation
    // ---------------------------------------------------------------

    @Test
    fun `updateExisting with SYNCED capsule escalates to PENDING_PUSH`() = runTest {
        val id = capsuleDao.insert(
            FlashCapsuleEntity(id = "sync_test", content = "Original", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, triggerSource = "test", createdAt = 1000L, updatedAt = 1000L, deletedAt = null, syncStatus = SyncStatusValues.SYNCED, contentMode = ContentModeValues.NOTE),
        )

        repository.updateExisting(id = "sync_test", rawContent = "Updated", capsuleType = CapsuleType.FLASH.name)

        val entity = capsuleDao.getById("sync_test")
        assertEquals(SyncStatusValues.PENDING_PUSH, entity!!.syncStatus)
    }

    @Test
    fun `updateExisting with LOCAL_ONLY capsule keeps syncStatus`() = runTest {
        val id = capsuleDao.insert(
            FlashCapsuleEntity(id = "local_test", content = "Original", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, triggerSource = "test", createdAt = 1000L, updatedAt = 1000L, deletedAt = null, syncStatus = SyncStatusValues.LOCAL_ONLY, contentMode = ContentModeValues.NOTE),
        )

        repository.updateExisting(id = "local_test", rawContent = "Updated", capsuleType = CapsuleType.FLASH.name)

        val entity = capsuleDao.getById("local_test")
        assertEquals(SyncStatusValues.LOCAL_ONLY, entity!!.syncStatus)
    }

    // ---------------------------------------------------------------
    // softDeleteById — edge cases
    // ---------------------------------------------------------------

    @Test
    fun `softDeleteById on already deleted capsule returns failure`() = runTest {
        val id = repository.insertNew(rawContent = "To double delete", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()

        // First soft delete succeeds
        assertTrue(repository.softDeleteById(id).isSuccess)

        // Second soft delete should fail
        val result = repository.softDeleteById(id)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CapsuleNotFoundException)
    }

    // ---------------------------------------------------------------
    // deleteHardById
    // ---------------------------------------------------------------

    @Test
    fun `deleteHardById removes entity from DAO`() = runTest {
        val id = repository.insertNew(rawContent = "To hard delete", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()

        repository.deleteHardById(id)

        assertNull("entity should be removed after hard delete", capsuleDao.getById(id))
    }

    // ---------------------------------------------------------------
    // togglePinned / toggleFavorite
    // ---------------------------------------------------------------

    @Test
    fun `togglePinned flips boolean value`() = runTest {
        val id = repository.insertNew(rawContent = "Toggle pinned test", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()

        assertFalse(capsuleDao.getById(id)!!.isPinned)

        repository.togglePinned(id)
        assertTrue("should be pinned after first toggle", capsuleDao.getById(id)!!.isPinned)

        repository.togglePinned(id)
        assertFalse("should be unpinned after second toggle", capsuleDao.getById(id)!!.isPinned)
    }

    @Test
    fun `togglePinned on non-existent id returns failure`() = runTest {
        val result = repository.togglePinned("non_existent")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CapsuleNotFoundException)
    }

    @Test
    fun `toggleFavorite flips boolean value`() = runTest {
        val id = repository.insertNew(rawContent = "Toggle fav test", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()

        assertFalse(capsuleDao.getById(id)!!.isFavorite)

        repository.toggleFavorite(id)
        assertTrue("should be favorite after first toggle", capsuleDao.getById(id)!!.isFavorite)

        repository.toggleFavorite(id)
        assertFalse("should be unfavorited after second toggle", capsuleDao.getById(id)!!.isFavorite)
    }

    @Test
    fun `toggleFavorite on non-existent id returns failure`() = runTest {
        val result = repository.toggleFavorite("non_existent")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CapsuleNotFoundException)
    }

    // ---------------------------------------------------------------
    // upsertDraft
    // ---------------------------------------------------------------

    @Test
    fun `upsertDraft with null id creates new capsule`() = runTest {
        val result = repository.upsertDraft(
            id = null,
            rawContent = "Draft note",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue(result.isSuccess)
        assertNotNull("should return non-null id", result.getOrNull())
        val id = result.getOrThrow()!!
        assertNotNull("entity should exist in DAO", capsuleDao.getById(id))
    }

    @Test
    fun `upsertDraft with existing id updates capsule`() = runTest {
        val originalId = repository.insertNew(rawContent = "Original", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()

        val result = repository.upsertDraft(
            id = originalId,
            rawContent = "Updated draft",
            capsuleType = CapsuleType.IMPORTANT.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue(result.isSuccess)
        assertEquals(originalId, result.getOrNull())

        val entity = capsuleDao.getById(originalId)
        assertEquals("Updated draft", entity!!.content)
        assertEquals(CapsuleType.IMPORTANT.name, entity.capsuleType)
    }

    @Test
    fun `upsertDraft with empty content returns success with same id (no-op)`() = runTest {
        val result = repository.upsertDraft(
            id = null,
            rawContent = "   ",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        )

        assertTrue("empty content should not fail", result.isSuccess)
        assertNull("no capsule should be created for empty content", result.getOrNull())
        assertTrue("DAO should be empty", capsuleDao.entities.isEmpty())
    }

    // ---------------------------------------------------------------
    // observeDeletedDesc
    // ---------------------------------------------------------------

    @Test
    fun `observeDeletedDesc returns only soft-deleted capsules`() = runTest {
        repository.insertNew(rawContent = "Active 1", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test")
        val toDelete = repository.insertNew(rawContent = "Deleted", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()
        repository.softDeleteById(toDelete)

        val deleted = repository.observeDeletedDesc().first()

        assertEquals(1, deleted.size)
        assertEquals(toDelete, deleted[0].id)
    }

    // ---------------------------------------------------------------
    // observeActiveFavoritesDesc
    // ---------------------------------------------------------------

    @Test
    fun `observeActiveFavoritesDesc returns only favorited non-deleted capsules`() = runTest {
        val favId = repository.insertNew(rawContent = "Fav", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test").getOrThrow()
        repository.insertNew(rawContent = "Normal", capsuleType = CapsuleType.FLASH.name, inputMethod = InputMethodValues.MANUAL, source = "test")
        repository.toggleFavorite(favId)

        val favs = repository.observeActiveFavoritesDesc().first()

        assertEquals(1, favs.size)
        assertEquals(favId, favs[0].id)
    }

    // ---------------------------------------------------------------
    // getMediaByRemotePath
    // ---------------------------------------------------------------

    @Test
    fun `getMediaByRemotePath returns correct item when capsuleId and remotePath match`() = runTest {
        val capsuleId = "capsule_media_test"
        val remotePath = "attachments/test_image.jpg"

        mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = capsuleId,
                    uri = "",
                    mimeType = "image/jpeg",
                    width = null,
                    height = null,
                    sizeBytes = null,
                    sortOrder = 0,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                    remotePath = remotePath,
                ),
            ),
        )

        val result = repository.getMediaByRemotePath(capsuleId, remotePath)

        assertNotNull("should find media by remote path", result)
        assertEquals("capsuleId should match", capsuleId, result!!.capsuleId)
        assertEquals("remotePath should match", remotePath, result.remotePath)
        assertEquals("mimeType should match", "image/jpeg", result.mimeType)
    }

    @Test
    fun `getMediaByRemotePath returns null when capsuleId does not match`() = runTest {
        val remotePath = "attachments/image.jpg"

        mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = "capsule_A",
                    uri = "",
                    mimeType = "image/jpeg",
                    width = null,
                    height = null,
                    sizeBytes = null,
                    sortOrder = 0,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                    remotePath = remotePath,
                ),
            ),
        )

        val result = repository.getMediaByRemotePath("capsule_B", remotePath)

        assertNull("should return null for mismatched capsuleId", result)
    }

    @Test
    fun `getMediaByRemotePath returns null for non-existent remotePath`() = runTest {
        val result = repository.getMediaByRemotePath("any_capsule", "non_existent.jpg")

        assertNull("should return null for non-existent remotePath", result)
    }

    // ---------------------------------------------------------------
    // toggleTodoItemDone
    // ---------------------------------------------------------------

    @Test
    fun `toggleTodoItemDone toggles isDone to true`() = runTest {
        val capsuleId = repository.insertNew(
            rawContent = "Todo capsule",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        todoItemDao.insertAll(
            listOf(
                TodoItemEntity(
                    capsuleId = capsuleId,
                    content = "Task 1",
                    sortOrder = 0,
                    isDone = false,
                    doneAt = null,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                ),
            ),
        )

        val items = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertEquals(1, items.size)
        val itemId = items[0].id

        val result = repository.toggleTodoItemDone(itemId, isDone = true)

        assertTrue("toggleTodoItemDone should succeed", result.isSuccess)

        val updatedItems = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertTrue("todo item should be marked done", updatedItems[0].isDone)
        assertNotNull("doneAt should be set", updatedItems[0].doneAt)
    }

    @Test
    fun `toggleTodoItemDone toggles isDone to false`() = runTest {
        val capsuleId = repository.insertNew(
            rawContent = "Todo capsule",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        todoItemDao.insertAll(
            listOf(
                TodoItemEntity(
                    capsuleId = capsuleId,
                    content = "Task done",
                    sortOrder = 0,
                    isDone = true,
                    doneAt = 2000L,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                ),
            ),
        )

        val items = todoItemDao.listByCapsuleIdSync(capsuleId)
        val itemId = items[0].id

        val result = repository.toggleTodoItemDone(itemId, isDone = false)

        assertTrue("toggleTodoItemDone should succeed", result.isSuccess)

        val updatedItems = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertFalse("todo item should be marked not done", updatedItems[0].isDone)
        assertNull("doneAt should be null", updatedItems[0].doneAt)
    }

    @Test
    fun `toggleTodoItemDone on non-existent item returns failure`() = runTest {
        val result = repository.toggleTodoItemDone(99999L, isDone = true)

        assertTrue("toggleTodoItemDone should fail for non-existent item", result.isFailure)
        assertTrue("exception should be IllegalStateException", result.exceptionOrNull() is IllegalStateException)
    }

    // ---------------------------------------------------------------
    // replaceTodoItems
    // ---------------------------------------------------------------

    @Test
    fun `replaceTodoItems succeeds with valid lines`() = runTest {
        val capsuleId = repository.insertTodoCapsule(
            rawContent = "Task A\nTask B",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        val lines = listOf(
            TodoLineDraft(text = "new task 1", isDone = false),
            TodoLineDraft(text = "new task 2", isDone = true),
        )
        val result = repository.replaceTodoItems(capsuleId, lines, CapsuleType.TODO.name)
        assertTrue(result.isSuccess)

        val items = todoItemDao.listByCapsuleIdSync(capsuleId)
        assertEquals(2, items.size)
        assertEquals("new task 1", items[0].content)
        assertEquals("new task 2", items[1].content)
        assertEquals(false, items[0].isDone)
        assertEquals(true, items[1].isDone)
    }

    // ---------------------------------------------------------------
    // applyRemoteNoteModify
    // ---------------------------------------------------------------

    @Test
    fun `applyRemoteNoteModify with non-jot path returns skip_not_jot`() = runTest {
        val result = repository.applyRemoteNoteModify(
            path = "random/file.txt",
            content = "",
            mtime = null,
            ctime = null,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = {},
        )

        assertEquals("skip_not_jot", result)
    }

    @Test
    fun `applyRemoteNoteModify creates new capsule from remote block`() = runTest {
        val capsuleId = "new-from-remote-1"
        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Remote content
            |
            |---
        """.trimMargin()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 2000000L,
            ctime = 1000000L,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = {},
        )

        assertEquals("ok", result)

        val entity = capsuleDao.getById(capsuleId)
        assertNotNull("new capsule should be created", entity)
        assertEquals("Remote content", entity!!.content)
        assertEquals(ContentModeValues.NOTE, entity.contentMode)
        assertEquals(SyncStatusValues.SYNCED, entity.syncStatus)
        assertEquals(InputMethodValues.MANUAL, entity.inputMethod)
        assertEquals("fns_sync", entity.triggerSource)
        assertEquals(1000000L, entity.createdAt)
        assertEquals(2000000L, entity.updatedAt)
    }

    @Test
    fun `applyRemoteNoteModify updates existing capsule when remote is newer`() = runTest {
        val capsuleId = "remote-newer-capsule"
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = capsuleId,
                content = "Old local content",
                capsuleType = CapsuleType.FLASH.name,
                inputMethod = InputMethodValues.MANUAL,
                triggerSource = "test",
                createdAt = 1000L,
                updatedAt = 1000L, // ancient — remote will be newer
                deletedAt = null,
                syncStatus = SyncStatusValues.SYNCED,
                contentMode = ContentModeValues.NOTE,
            ),
        )

        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Updated remote content
            |
            |---
        """.trimMargin()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 3000000L,
            ctime = null,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = {},
        )

        assertEquals("ok", result)

        val entity = capsuleDao.getById(capsuleId)
        assertNotNull(entity)
        assertEquals("Updated remote content", entity!!.content)
        assertEquals(SyncStatusValues.SYNCED, entity.syncStatus)
        assertEquals(3000000L, entity.updatedAt)
    }

    @Test
    fun `applyRemoteNoteModify marks conflict when local is newer`() = runTest {
        val capsuleId = "local-newer-capsule"
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = capsuleId,
                content = "Newer local content",
                capsuleType = CapsuleType.FLASH.name,
                inputMethod = InputMethodValues.MANUAL,
                triggerSource = "test",
                createdAt = 9999999999999L,
                updatedAt = 9999999999999L, // far future
                deletedAt = null,
                syncStatus = SyncStatusValues.SYNCED,
                contentMode = ContentModeValues.NOTE,
            ),
        )

        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Stale remote content
            |
            |---
        """.trimMargin()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 4000000L,
            ctime = null,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = {},
        )

        assertEquals("ok", result)

        val entity = capsuleDao.getById(capsuleId)
        assertNotNull(entity)
        // Local content should be preserved
        assertEquals("Newer local content", entity!!.content)
        // Sync status should be CONFLICT
        assertEquals(SyncStatusValues.CONFLICT, entity.syncStatus)
    }

    @Test
    fun `applyRemoteNoteModify collects image attachment pulls`() = runTest {
        val capsuleId = "attach-pull-capsule"
        val remotePath = "MindDump/attachments/test-image.jpg"

        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Content with image attachment
            |
            |![[$remotePath]]
            |
            |---
        """.trimMargin()

        val capturedPulls = mutableListOf<Pair<String, String>>()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 5000000L,
            ctime = 1000000L,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = { pulls -> capturedPulls.addAll(pulls) },
        )

        assertEquals("ok", result)

        assertTrue("pulls should contain the image attachment", capturedPulls.isNotEmpty())
        assertTrue(capturedPulls.any { it.first == capsuleId && it.second == remotePath })
    }

    @Test
    fun `applyRemoteNoteModify skips pull for file-type attachment`() = runTest {
        val capsuleId = "file-attach-capsule"
        val remotePath = "MindDump/attachments/document.pdf"

        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Content with file attachment
            |
            |[[$remotePath]]
            |
            |---
        """.trimMargin()

        val capturedPulls = mutableListOf<Pair<String, String>>()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 6000000L,
            ctime = 1000000L,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = { pulls -> capturedPulls.addAll(pulls) },
        )

        assertEquals("ok", result)

        assertTrue("file-type attachment should not generate a pull", capturedPulls.isEmpty())
    }

    @Test
    fun `applyRemoteNoteModify replaces existing block in jot file cache`() = runTest {
        val capsuleId = "block-to-replace-in-cache"

        // Write existing jot file cache
        val existingCache = """
            |### 2026-05-16 08:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 08:30:00
            |
            |Old content
            |
            |---
        """.trimMargin()
        repository.writeJotDayFileCache("20260516", existingCache)

        // Create local entity with low updatedAt so remote will replace it
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = capsuleId,
                content = "Old content",
                capsuleType = CapsuleType.FLASH.name,
                inputMethod = InputMethodValues.MANUAL,
                triggerSource = "test",
                createdAt = 1000L,
                updatedAt = 1000L,
                deletedAt = null,
                syncStatus = SyncStatusValues.SYNCED,
                contentMode = ContentModeValues.NOTE,
            ),
        )

        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Updated content from remote
            |
            |---
        """.trimMargin()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 3000000L,
            ctime = null,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = {},
        )

        assertEquals("ok", result)

        val cached = repository.readJotDayFileCache("20260516")
        assertTrue("cache should contain the capsule ID", cached.contains(capsuleId))
        assertTrue("cache should contain updated content", cached.contains("Updated content from remote"))
        assertFalse("cache should not contain old content", cached.contains("Old content"))
    }

    @Test
    fun `applyRemoteNoteModify with no existing cache writes full remote content`() = runTest {
        val capsuleId = "no-cache-capsule"

        // Verify cache is empty
        val emptyCached = repository.readJotDayFileCache("20260516")
        assertTrue("cache should be initially empty", emptyCached.isEmpty())

        val remoteContent = """
            |### 2026-05-16 10:00:00
            |#### id: $capsuleId
            |#### updatedAt: 2026-05-16 12:00:00
            |
            |Direct write
            |
            |---
        """.trimMargin()

        val result = repository.applyRemoteNoteModify(
            path = "MindDump/jots/mindump-20260516.md",
            content = remoteContent,
            mtime = 8000000L,
            ctime = 7000000L,
            notePathPrefix = "MindDump/jots",
            filenameFormat = "mindump-{date}.md",
            onPulls = {},
        )

        assertEquals("ok", result)

        val cached = repository.readJotDayFileCache("20260516")
        assertTrue("cache should contain capsule ID", cached.contains(capsuleId))
        assertTrue("cache should contain content text", cached.contains("Direct write"))
    }

    // ---------------------------------------------------------------
    // buildJotBlockForOutbound — attachment remotePath generation
    // ---------------------------------------------------------------

    @Test
    fun `buildJotBlockForOutbound generates remotePath for media without one`() = runTest {
        val capsuleId = "outbound-attach-test"
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = capsuleId,
                content = "Capsule with image",
                capsuleType = CapsuleType.FLASH.name,
                inputMethod = InputMethodValues.MANUAL,
                triggerSource = "test",
                createdAt = 1000L,
                updatedAt = 1000L,
                deletedAt = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        // Media item with uri set but remotePath = null (newly added image)
        val mediaIds = mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = capsuleId,
                    uri = "file:///tmp/test_image.png",
                    mimeType = "image/png",
                    width = 100,
                    height = 100,
                    sizeBytes = 1024,
                    sortOrder = 0,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                    remotePath = null,
                ),
            ),
        )
        assertTrue(mediaIds.isNotEmpty())
        val mediaId = mediaIds.first()

        val block = repository.buildJotBlockForOutbound(
            entity = capsuleDao.getById(capsuleId)!!,
            path = "MindDump/jots/mindump-20260516.md",
            useFixedTag = false,
            fixedTag = "",
        )

        // remotePath should be generated
        assertTrue(
            "attachments should not be empty after remotePath generation",
            block.attachments.isNotEmpty(),
        )
        val generatedPath = block.attachments.first()
        assertTrue(
            "generated path should start with attachments/",
            generatedPath.startsWith("attachments/"),
        )
        assertTrue(
            "generated path should end with .png",
            generatedPath.endsWith(".png"),
        )

        // The media item in the DAO should have been updated with the generated path
        val updatedMedia = mediaItemDao.getById(mediaId)
        assertNotNull("media should still exist", updatedMedia)
        assertNotNull("remotePath should be persisted", updatedMedia!!.remotePath)
        assertEquals(generatedPath, updatedMedia.remotePath)
    }

    @Test
    fun `buildJotBlockForOutbound preserves existing remotePath on media`() = runTest {
        val capsuleId = "outbound-attach-existing-path"
        val existingPath = "attachments/existing-uuid.jpg"
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = capsuleId,
                content = "Capsule with pre-synced image",
                capsuleType = CapsuleType.FLASH.name,
                inputMethod = InputMethodValues.MANUAL,
                triggerSource = "test",
                createdAt = 1000L,
                updatedAt = 1000L,
                deletedAt = null,
                syncStatus = SyncStatusValues.PENDING_PUSH,
                contentMode = ContentModeValues.NOTE,
            ),
        )
        mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = capsuleId,
                    uri = "file:///tmp/existing_image.png",
                    mimeType = "image/jpeg",
                    width = null,
                    height = null,
                    sizeBytes = null,
                    sortOrder = 0,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                    remotePath = existingPath,
                ),
            ),
        )

        val block = repository.buildJotBlockForOutbound(
            entity = capsuleDao.getById(capsuleId)!!,
            path = "MindDump/jots/mindump-20260516.md",
            useFixedTag = false,
            fixedTag = "",
        )

        assertTrue("attachments should not be empty", block.attachments.isNotEmpty())
        assertEquals(
            "existing remotePath should be preserved",
            existingPath,
            block.attachments.first(),
        )
        assertEquals(
            "mimeType is image/jpeg so type should be image",
            "image",
            block.attachmentTypes.first(),
        )
    }

    @Test
    fun `buildJotBlockForOutbound with no media returns empty attachments`() = runTest {
        val capsuleId = "outbound-no-media"
        capsuleDao.insert(
            FlashCapsuleEntity(
                id = capsuleId,
                content = "Text-only capsule",
                capsuleType = CapsuleType.FLASH.name,
                inputMethod = InputMethodValues.MANUAL,
                triggerSource = "test",
                createdAt = 1000L,
                updatedAt = 1000L,
                deletedAt = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
                contentMode = ContentModeValues.NOTE,
            ),
        )

        val block = repository.buildJotBlockForOutbound(
            entity = capsuleDao.getById(capsuleId)!!,
            path = "MindDump/jots/mindump-20260516.md",
            useFixedTag = false,
            fixedTag = "",
        )

        assertTrue("no-media capsule should have empty attachments", block.attachments.isEmpty())
        assertTrue("no-media capsule should have empty attachment types", block.attachmentTypes.isEmpty())
    }

    @Test
    fun `replaceTodoItems removes old media and cleans up files`() = runTest {
        val capsuleId = repository.insertTodoCapsule(
            rawContent = "task 1\ntask 2",
            capsuleType = CapsuleType.TODO.name,
            inputMethod = InputMethodValues.MANUAL,
            source = "test",
        ).getOrThrow()

        val file = File(appFilesDir, "attachments/old.jpg")
        file.parentFile?.mkdirs()
        file.writeText("content")
        mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = capsuleId,
                    uri = file.toURI().toString(),
                    mimeType = "image/jpeg",
                    width = null,
                    height = null,
                    sizeBytes = null,
                    sortOrder = 0,
                    createdAt = 1000L,
                    updatedAt = 1000L,
                ),
            ),
        )
        assertTrue(file.exists())

        val lines = listOf(TodoLineDraft(text = "task", isDone = false))
        val result = repository.replaceTodoItems(capsuleId, lines, CapsuleType.TODO.name)
        assertTrue(result.isSuccess)

        assertFalse("Old attachment file should be deleted", file.exists())
        assertEquals(0, mediaItemDao.listByCapsuleIdSync(capsuleId).size)
    }
}
