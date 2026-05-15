package com.minddump.core.data.sync

import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.SyncStatusValues
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeFlashCapsuleDao : FlashCapsuleDao {
    val entities = ConcurrentHashMap<String, FlashCapsuleEntity>()

    override fun insert(entity: FlashCapsuleEntity): Long { entities[entity.id] = entity; return 1L }
    override fun update(entity: FlashCapsuleEntity): Int = if (entities.containsKey(entity.id)) { entities[entity.id] = entity; 1 } else 0
    override fun getById(id: String): FlashCapsuleEntity? = entities[id]
    override fun updateSyncStatusById(id: String, syncStatus: String): Int {
        entities[id]?.let { entities[id] = it.copy(syncStatus = syncStatus) }
        return if (entities.containsKey(id)) 1 else 0
    }
    override fun updateSyncStatusByIdIfUpdatedAt(id: String, syncStatus: String, expectedUpdatedAt: Long): Int {
        val e = entities[id] ?: return 0
        return if (e.updatedAt == expectedUpdatedAt) { entities[id] = e.copy(syncStatus = syncStatus); 1 } else 0
    }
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
    override fun listPendingPushNotes(noteMode: String, pendingStatuses: List<String>): List<FlashCapsuleEntity> =
        entities.values.filter { it.contentMode == noteMode && it.syncStatus in pendingStatuses }
    override fun updateAttributionSource(id: String, source: String?): Int = 0
}

private class FakePendingRemoteDeletionDao : PendingRemoteDeletionDao {
    val entities = mutableListOf<PendingRemoteDeletionEntity>()
    override fun listAll(): List<PendingRemoteDeletionEntity> = entities.toList()
    override fun insert(entity: PendingRemoteDeletionEntity): Long { entities.add(entity); return 1L }
    override fun deleteById(id: Long): Int = entities.indexOfFirst { it.id == id }.let { if (it >= 0) { entities.removeAt(it); 1 } else 0 }
}

class CapsuleSyncHelperTest {

    private lateinit var capsuleDao: FakeFlashCapsuleDao
    private lateinit var pendingRemoteDeletionDao: FakePendingRemoteDeletionDao
    private lateinit var helper: CapsuleSyncHelper

    @Before
    fun setup() {
        capsuleDao = FakeFlashCapsuleDao()
        pendingRemoteDeletionDao = FakePendingRemoteDeletionDao()
        helper = CapsuleSyncHelper(
            capsuleDao = capsuleDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        )
    }

    private fun insertNoteCapsule(
        id: String = "note_1",
        syncStatus: String = SyncStatusValues.LOCAL_ONLY,
        updatedAt: Long = 1000L,
    ): FlashCapsuleEntity {
        val entity = FlashCapsuleEntity(
            id = id,
            content = "test",
            capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = 1000L,
            updatedAt = updatedAt,
            deletedAt = null,
            syncStatus = syncStatus,
            contentMode = ContentModeValues.NOTE,
        )
        capsuleDao.insert(entity)
        return entity
    }

    private fun insertTodoCapsule(id: String = "todo_1"): FlashCapsuleEntity {
        val entity = FlashCapsuleEntity(
            id = id,
            content = "todo",
            capsuleType = "TODO",
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = 1000L,
            updatedAt = 1000L,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = ContentModeValues.TODO,
        )
        capsuleDao.insert(entity)
        return entity
    }

    // ---------------------------------------------------------------
    // listPendingPushNoteCapsules
    // ---------------------------------------------------------------

    @Test
    fun `listPendingPushNoteCapsules returns PENDING_PUSH and SYNC_FAILED notes`() = runTest {
        insertNoteCapsule("push", SyncStatusValues.PENDING_PUSH)
        insertNoteCapsule("failed", SyncStatusValues.SYNC_FAILED)
        insertNoteCapsule("local", SyncStatusValues.LOCAL_ONLY)
        insertTodoCapsule()

        val result = helper.listPendingPushNoteCapsules()
        assertEquals(2, result.size)
        assertTrue(result.any { it.id == "push" })
        assertTrue(result.any { it.id == "failed" })
    }

    @Test
    fun `listPendingPushNoteCapsules includes LOCAL_ONLY when requested`() = runTest {
        insertNoteCapsule("push", SyncStatusValues.PENDING_PUSH)
        insertNoteCapsule("local", SyncStatusValues.LOCAL_ONLY)

        val result = helper.listPendingPushNoteCapsules(includeStaleLocalOnlyNotes = true)
        assertEquals(2, result.size)
    }

    @Test
    fun `listPendingPushNoteCapsules excludes TODO mode capsules`() = runTest {
        insertNoteCapsule("note", SyncStatusValues.PENDING_PUSH)
        insertTodoCapsule("todo")

        val result = helper.listPendingPushNoteCapsules()
        assertEquals(1, result.size)
        assertEquals("note", result[0].id)
    }

    // ---------------------------------------------------------------
    // updateSyncStatus
    // ---------------------------------------------------------------

    @Test
    fun `updateSyncStatus updates syncStatus`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.LOCAL_ONLY)
        helper.updateSyncStatus("c1", SyncStatusValues.PENDING_PUSH)
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("c1")!!.syncStatus)
    }

    // ---------------------------------------------------------------
    // updateSyncStatusIfUpdatedAt
    // ---------------------------------------------------------------

    @Test
    fun `updateSyncStatusIfUpdatedAt succeeds when timestamp matches`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.LOCAL_ONLY, updatedAt = 1000L)
        val result = helper.updateSyncStatusIfUpdatedAt("c1", SyncStatusValues.SYNCED, 1000L)
        assertTrue(result)
        assertEquals(SyncStatusValues.SYNCED, capsuleDao.getById("c1")!!.syncStatus)
    }

    @Test
    fun `updateSyncStatusIfUpdatedAt fails when timestamp does not match`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.LOCAL_ONLY, updatedAt = 1000L)
        val result = helper.updateSyncStatusIfUpdatedAt("c1", SyncStatusValues.SYNCED, 999L)
        assertFalse(result)
        assertEquals(SyncStatusValues.LOCAL_ONLY, capsuleDao.getById("c1")!!.syncStatus)
    }

    // ---------------------------------------------------------------
    // markNoteSyncedAfterPushIfUpdatedAt
    // ---------------------------------------------------------------

    @Test
    fun `markNoteSyncedAfterPushIfUpdatedAt succeeds for NOTE with matching timestamp`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.PENDING_PUSH, updatedAt = 1000L)
        val result = helper.markNoteSyncedAfterPushIfUpdatedAt("c1", 1000L)
        assertTrue(result)
        assertEquals(SyncStatusValues.SYNCED, capsuleDao.getById("c1")!!.syncStatus)
    }

    @Test
    fun `markNoteSyncedAfterPushIfUpdatedAt fails for non-existent id`() = runTest {
        val result = helper.markNoteSyncedAfterPushIfUpdatedAt("nonexistent", 1000L)
        assertFalse(result)
    }

    @Test
    fun `markNoteSyncedAfterPushIfUpdatedAt fails for TODO mode capsule`() = runTest {
        insertTodoCapsule("todo")
        val result = helper.markNoteSyncedAfterPushIfUpdatedAt("todo", 1000L)
        assertFalse(result)
    }

    @Test
    fun `markNoteSyncedAfterPushIfUpdatedAt fails when timestamp does not match`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.PENDING_PUSH, updatedAt = 1000L)
        val result = helper.markNoteSyncedAfterPushIfUpdatedAt("c1", 999L)
        assertFalse(result)
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("c1")!!.syncStatus)
    }

    // ---------------------------------------------------------------
    // listPendingRemoteDeletions / deletePendingRemoteDeletion
    // ---------------------------------------------------------------

    @Test
    fun `listPendingRemoteDeletions returns all entries`() = runTest {
        pendingRemoteDeletionDao.insert(PendingRemoteDeletionEntity(remotePath = "a.jpg", createdAt = 100L))
        pendingRemoteDeletionDao.insert(PendingRemoteDeletionEntity(remotePath = "b.jpg", createdAt = 200L))

        val result = helper.listPendingRemoteDeletions()
        assertEquals(2, result.size)
    }

    @Test
    fun `deletePendingRemoteDeletion removes entry`() = runTest {
        pendingRemoteDeletionDao.insert(PendingRemoteDeletionEntity(id = 1L, remotePath = "a.jpg", createdAt = 100L))
        helper.deletePendingRemoteDeletion(1L)
        assertTrue(helper.listPendingRemoteDeletions().isEmpty())
    }

    // ---------------------------------------------------------------
    // markPendingPushAfterAttachmentUploadFailure
    // ---------------------------------------------------------------

    @Test
    fun `markPendingPushAfterAttachmentUploadFailure rolls back SYNCED notes`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.SYNCED)
        insertNoteCapsule("c2", SyncStatusValues.SYNCED)

        helper.markPendingPushAfterAttachmentUploadFailure(listOf("c1", "c2"))
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("c1")!!.syncStatus)
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("c2")!!.syncStatus)
    }

    @Test
    fun `markPendingPushAfterAttachmentUploadFailure skips non-SYNCED notes`() = runTest {
        insertNoteCapsule("c1", SyncStatusValues.LOCAL_ONLY)
        insertNoteCapsule("c2", SyncStatusValues.SYNCED)

        helper.markPendingPushAfterAttachmentUploadFailure(listOf("c1", "c2"))
        assertEquals(SyncStatusValues.LOCAL_ONLY, capsuleDao.getById("c1")!!.syncStatus)
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("c2")!!.syncStatus)
    }

    @Test
    fun `markPendingPushAfterAttachmentUploadFailure skips non-NOTE capsules`() = runTest {
        insertTodoCapsule("todo")
        capsuleDao.getById("todo")!!.let {
            capsuleDao.update(it.copy(syncStatus = SyncStatusValues.SYNCED))
        }

        helper.markPendingPushAfterAttachmentUploadFailure(listOf("todo"))
        assertEquals(SyncStatusValues.SYNCED, capsuleDao.getById("todo")!!.syncStatus)
    }

    @Test
    fun `markPendingPushAfterAttachmentUploadFailure skips deleted capsules`() = runTest {
        val entity = FlashCapsuleEntity(
            id = "deleted",
            content = "test",
            capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = 1000L,
            updatedAt = 1000L,
            deletedAt = 2000L,
            syncStatus = SyncStatusValues.SYNCED,
            contentMode = ContentModeValues.NOTE,
        )
        capsuleDao.insert(entity)

        helper.markPendingPushAfterAttachmentUploadFailure(listOf("deleted"))
        assertEquals(SyncStatusValues.SYNCED, capsuleDao.getById("deleted")!!.syncStatus)
    }

    @Test
    fun `markPendingPushAfterAttachmentUploadFailure handles empty list`() = runTest {
        helper.markPendingPushAfterAttachmentUploadFailure(emptyList())
    }
}
