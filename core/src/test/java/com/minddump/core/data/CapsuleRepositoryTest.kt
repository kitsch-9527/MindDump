package com.minddump.core.data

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
import kotlinx.coroutines.flow.Flow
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
        flowOf(entities.values.filter { it.deletedAt == null }.sortedByDescending { it.updatedAt })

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
    private lateinit var repository: CapsuleRepository

    @Before
    fun setup() {
        capsuleDao = FakeFlashCapsuleDao()
        todoItemDao = FakeTodoItemDao()
        mediaItemDao = FakeCapsuleMediaItemDao()
        pendingRemoteDeletionDao = FakePendingRemoteDeletionDao()
        appFilesDir = File(System.getProperty("java.io.tmpdir"), "md_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        repository = CapsuleRepository(
            capsuleDao = capsuleDao,
            todoItemDao = todoItemDao,
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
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
}
