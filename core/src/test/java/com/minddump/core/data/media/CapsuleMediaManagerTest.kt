package com.minddump.core.data.media

import com.minddump.core.data.CapsuleNotFoundException
import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleFirstMediaRow
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.domain.ActiveCapsuleFirstMedia
import com.minddump.core.domain.CapsuleMediaItem
import java.io.File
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
    override fun updateSyncStatusById(id: String, syncStatus: String): Int = 0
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

private class FakeCapsuleMediaItemDao : CapsuleMediaItemDao {
    val entities = ConcurrentHashMap<Long, CapsuleMediaItemEntity>()
    private var nextId = 1L

    override fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleMediaItemEntity>> =
        flowOf(entities.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder })

    override fun listByCapsuleIdSync(capsuleId: String): List<CapsuleMediaItemEntity> =
        entities.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun getById(id: Long): CapsuleMediaItemEntity? = entities[id]

    override fun countByUri(uri: String): Int = entities.values.count { it.uri == uri }

    override fun insertAll(items: List<CapsuleMediaItemEntity>): List<Long> {
        val ids = items.map { entity ->
            val id = nextId++
            entities[id] = entity.copy(id = id)
            id
        }
        return ids
    }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = entities.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { entities.remove(it) }
        return ids.size
    }

    override fun deleteById(id: Long): Int = if (entities.remove(id) != null) 1 else 0

    override fun updateRemotePathWithTimestamp(id: Long, remotePath: String, updatedAt: Long): Int =
        entities[id]?.let { entities[id] = it.copy(remotePath = remotePath); 1 } ?: 0

    override fun updateRemotePath(id: Long, remotePath: String): Int =
        entities[id]?.let { entities[id] = it.copy(remotePath = remotePath); 1 } ?: 0

    override fun listAllWithRemotePath(): List<CapsuleMediaItemEntity> =
        entities.values.filter { it.remotePath != null }

    override fun getByRemotePath(capsuleId: String, remotePath: String): CapsuleMediaItemEntity? =
        entities.values.firstOrNull { it.capsuleId == capsuleId && it.remotePath == remotePath }

    override fun updateDownloadedMedia(id: Long, uri: String, mimeType: String, width: Int?, height: Int?, sizeBytes: Long?, updatedAt: Long): Int =
        entities[id]?.let { entities[id] = it.copy(uri = uri, mimeType = mimeType, width = width, height = height, sizeBytes = sizeBytes); 1 } ?: 0

    override fun observeFirstMediaForActiveCapsules(): Flow<List<CapsuleFirstMediaRow>> =
        flowOf(
            entities.values
                .filter { it.sortOrder == entities.values.filter { e -> e.capsuleId == it.capsuleId }.minOfOrNull { e -> e.sortOrder } }
                .map { CapsuleFirstMediaRow(capsuleId = it.capsuleId, uri = it.uri, remotePath = it.remotePath) }
        )

    override fun observeMediaForActiveCapsules(): Flow<List<com.minddump.core.data.local.CapsuleActiveMediaRow>> =
        flowOf(emptyList())
}

private class FakePendingRemoteDeletionDao : PendingRemoteDeletionDao {
    val entities = mutableListOf<PendingRemoteDeletionEntity>()
    override fun listAll(): List<PendingRemoteDeletionEntity> = entities.toList()
    override fun insert(entity: PendingRemoteDeletionEntity): Long { entities.add(entity); return 1L }
    override fun deleteById(id: Long): Int = 0
}

class CapsuleMediaManagerTest {

    private lateinit var capsuleDao: FakeFlashCapsuleDao
    private lateinit var mediaItemDao: FakeCapsuleMediaItemDao
    private lateinit var pendingRemoteDeletionDao: FakePendingRemoteDeletionDao
    private lateinit var appFilesDir: File
    private lateinit var jotBlockBuilder: JotBlockBuilder
    private lateinit var manager: CapsuleMediaManager

    /** Resolved canonical tmp root so file URIs match canonical paths used by CapsuleMediaManager. */
    private fun tmpDir(name: String): File =
        File(System.getProperty("java.io.tmpdir"), name).canonicalFile

    @Before
    fun setup() {
        capsuleDao = FakeFlashCapsuleDao()
        mediaItemDao = FakeCapsuleMediaItemDao()
        pendingRemoteDeletionDao = FakePendingRemoteDeletionDao()
        appFilesDir = tmpDir("md_media_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        jotBlockBuilder = JotBlockBuilder()
        manager = CapsuleMediaManager(
            capsuleDao = capsuleDao,
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
            jotBlockBuilder = jotBlockBuilder,
        )
    }

    @After
    fun teardown() {
        appFilesDir.deleteRecursively()
    }

    private fun insertNoteCapsule(id: String = "capsule_1"): FlashCapsuleEntity {
        val entity = FlashCapsuleEntity(
            id = id,
            content = "test note",
            capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = 1000L,
            updatedAt = 1000L,
            deletedAt = null,
            syncStatus = SyncStatusValues.SYNCED,
            contentMode = ContentModeValues.NOTE,
        )
        capsuleDao.insert(entity)
        return entity
    }

    private fun insertTodoCapsule(id: String = "todo_1"): FlashCapsuleEntity {
        val entity = FlashCapsuleEntity(
            id = id,
            content = "test todo",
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
    // observeMediaItems
    // ---------------------------------------------------------------

    @Test
    fun `observeMediaItems emits items for capsule`() = runTest {
        insertNoteCapsule()
        val ids = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        assertTrue(ids.isSuccess)

        val items = manager.observeMediaItems("capsule_1").first()
        assertEquals(1, items.size)
        assertEquals("image/jpeg", items[0].mimeType)
    }

    @Test
    fun `observeMediaItems emits empty for unknown capsule`() = runTest {
        val items = manager.observeMediaItems("nonexistent").first()
        assertTrue(items.isEmpty())
    }

    // ---------------------------------------------------------------
    // addMedia
    // ---------------------------------------------------------------

    @Test
    fun `addMedia fails when capsule not found`() = runTest {
        val result = manager.addMedia("unknown", "file:///test.jpg", "image/jpeg")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is CapsuleNotFoundException)
    }

    @Test
    fun `addMedia fails for TODO mode capsule`() = runTest {
        insertTodoCapsule()
        val result = manager.addMedia("todo_1", "file:///test.jpg", "image/jpeg")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals("todo_mode_media_not_supported", result.exceptionOrNull()!!.message)
    }

    @Test
    fun `addMedia sets sortOrder incrementally`() = runTest {
        insertNoteCapsule()
        manager.addMedia("capsule_1", "file:///a.jpg", "image/jpeg", sizeBytes = 100L)
        manager.addMedia("capsule_1", "file:///b.jpg", "image/jpeg", sizeBytes = 200L)

        val items = mediaItemDao.listByCapsuleIdSync("capsule_1")
        assertEquals(2, items.size)
        assertEquals(0, items[0].sortOrder)
        assertEquals(1, items[1].sortOrder)
    }

    @Test
    fun `addMedia updates capsule syncStatus when SYNCED`() = runTest {
        insertNoteCapsule()
        manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        val updated = capsuleDao.getById("capsule_1")!!
        assertEquals(SyncStatusValues.PENDING_PUSH, updated.syncStatus)
    }

    @Test
    fun `addMedia does not change syncStatus when already PENDING_PUSH`() = runTest {
        val entity = FlashCapsuleEntity(
            id = "capsule_push",
            content = "test",
            capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = 1000L,
            updatedAt = 1000L,
            deletedAt = null,
            syncStatus = SyncStatusValues.PENDING_PUSH,
            contentMode = ContentModeValues.NOTE,
        )
        capsuleDao.insert(entity)
        manager.addMedia("capsule_push", "file:///test.jpg", "image/jpeg")
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("capsule_push")!!.syncStatus)
    }

    // ---------------------------------------------------------------
    // listMediaItemsSync
    // ---------------------------------------------------------------

    @Test
    fun `listMediaItemsSync returns all items for capsule`() = runTest {
        insertNoteCapsule()
        manager.addMedia("capsule_1", "file:///a.jpg", "image/jpeg")
        manager.addMedia("capsule_1", "file:///b.jpg", "image/png")

        val items = manager.listMediaItemsSync("capsule_1")
        assertEquals(2, items.size)
    }

    // ---------------------------------------------------------------
    // removeMediaItem
    // ---------------------------------------------------------------

    @Test
    fun `removeMediaItem fails when not found`() = runTest {
        val result = manager.removeMediaItem(999L)
        assertTrue(result.isFailure)
    }

    @Test
    fun `removeMediaItem deletes media and adds pending deletion`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        assertTrue(added.isSuccess)
        val id = added.getOrThrow().id

        val result = manager.removeMediaItem(id)
        assertTrue(result.isSuccess)
        assertNull(mediaItemDao.getById(id))
    }

    @Test
    fun `removeMediaItem inserts pendingRemoteDeletion when media has remotePath`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        val mediaId = added.getOrThrow().id

        mediaItemDao.updateRemotePath(mediaId, "attachments/test.jpg")

        manager.removeMediaItem(mediaId)
        assertEquals(1, pendingRemoteDeletionDao.listAll().size)
        assertEquals("attachments/test.jpg", pendingRemoteDeletionDao.listAll()[0].remotePath)
    }

    @Test
    fun `removeMediaItem updates capsule syncStatus when SYNCED`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")

        capsuleDao.getById("capsule_1")!!.let {
            capsuleDao.update(it.copy(syncStatus = SyncStatusValues.SYNCED))
        }

        manager.removeMediaItem(added.getOrThrow().id)
        assertEquals(SyncStatusValues.PENDING_PUSH, capsuleDao.getById("capsule_1")!!.syncStatus)
    }

    // ---------------------------------------------------------------
    // observeActiveFirstMedia
    // ---------------------------------------------------------------

    @Test
    fun `observeActiveFirstMedia returns first media per capsule`() = runTest {
        insertNoteCapsule("c1")
        insertNoteCapsule("c2")
        manager.addMedia("c1", "file:///c1_first.jpg", "image/jpeg")
        manager.addMedia("c1", "file:///c1_second.jpg", "image/jpeg")
        manager.addMedia("c2", "file:///c2_first.jpg", "image/jpeg")

        val result = manager.observeActiveFirstMedia().first()
        assertEquals("file:///c1_first.jpg", result["c1"]?.uri)
        assertEquals("file:///c2_first.jpg", result["c2"]?.uri)
    }

    // ---------------------------------------------------------------
    // listAllMediaWithRemotePath
    // ---------------------------------------------------------------

    @Test
    fun `listAllMediaWithRemotePath returns only items with remotePath set`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///a.jpg", "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/a.jpg")
        manager.addMedia("capsule_1", "file:///b.jpg", "image/jpeg") // no remotePath

        val items = manager.listAllMediaWithRemotePath()
        assertEquals(1, items.size)
    }

    // ---------------------------------------------------------------
    // localAttachmentFileForRemotePath
    // ---------------------------------------------------------------

    @Test
    fun `localAttachmentFileForRemotePath returns null for empty path`() {
        assertNull(manager.localAttachmentFileForRemotePath(""))
        assertNull(manager.localAttachmentFileForRemotePath("  "))
    }

    @Test
    fun `localAttachmentFileForRemotePath returns null for path traversal`() {
        assertNull(manager.localAttachmentFileForRemotePath("../etc/passwd"))
        assertNull(manager.localAttachmentFileForRemotePath("../../secret"))
        assertNull(manager.localAttachmentFileForRemotePath("/absolute/path"))
    }

    @Test
    fun `localAttachmentFileForRemotePath returns null for non-existent file`() {
        val result = manager.localAttachmentFileForRemotePath("attachments/nonexistent.jpg")
        assertNull(result)
    }

    @Test
    fun `localAttachmentFileForRemotePath returns file for valid path`() {
        val file = File(appFilesDir, "attachments/valid.jpg")
        file.parentFile?.mkdirs()
        file.writeText("content")

        val result = manager.localAttachmentFileForRemotePath("attachments/valid.jpg")
        assertNotNull(result)
        assertEquals(file.canonicalPath, result!!.canonicalPath)
    }

    // ---------------------------------------------------------------
    // getMediaByRemotePath
    // ---------------------------------------------------------------

    @Test
    fun `getMediaByRemotePath returns matching item`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/test.jpg")

        val result = manager.getMediaByRemotePath("capsule_1", "attachments/test.jpg")
        assertNotNull(result)
        assertEquals("image/jpeg", result!!.mimeType)
    }

    @Test
    fun `getMediaByRemotePath returns null when capsuleId does not match`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/test.jpg")

        assertNull(manager.getMediaByRemotePath("other_capsule", "attachments/test.jpg"))
    }

    @Test
    fun `getMediaByRemotePath returns null for non-existent path`() = runTest {
        assertNull(manager.getMediaByRemotePath("capsule_1", "nonexistent.jpg"))
    }

    // ---------------------------------------------------------------
    // insertPlaceholderMedia
    // ---------------------------------------------------------------

    @Test
    fun `insertPlaceholderMedia creates media with empty URI and remotePath`() = runTest {
        insertNoteCapsule()
        manager.insertPlaceholderMedia("capsule_1", "attachments/downloading.jpg", "image/png")

        val items = mediaItemDao.listByCapsuleIdSync("capsule_1")
        assertEquals(1, items.size)
        assertEquals("", items[0].uri)
        assertEquals("attachments/downloading.jpg", items[0].remotePath)
    }

    // ---------------------------------------------------------------
    // updateMediaAfterDownload
    // ---------------------------------------------------------------

    @Test
    fun `updateMediaAfterDownload updates media fields`() = runTest {
        insertNoteCapsule()
        manager.insertPlaceholderMedia("capsule_1", "attachments/downloaded.jpg", "image/png")

        val localFile = File(appFilesDir, "attachments/downloaded.jpg")
        localFile.parentFile?.mkdirs()
        localFile.writeText("data")

        manager.updateMediaAfterDownload(
            capsuleId = "capsule_1",
            remotePath = "attachments/downloaded.jpg",
            localFile = localFile,
            mimeType = "image/jpeg",
            width = 800,
            height = 600,
            sizeBytes = localFile.length(),
        )

        val items = mediaItemDao.listByCapsuleIdSync("capsule_1")
        assertEquals(1, items.size)
        assertEquals(localFile.toURI().toString(), items[0].uri)
        assertEquals(800, items[0].width)
        assertEquals(600, items[0].height)
    }

    // ---------------------------------------------------------------
    // applyInboundAttachmentRemotePathsIfNeeded
    // ---------------------------------------------------------------

    @Test
    fun `applyInboundAttachmentRemotePathsIfNeeded assigns remote path to first unassigned item`() = runTest {
        insertNoteCapsule()
        manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")

        manager.applyInboundAttachmentRemotePathsIfNeeded("capsule_1", listOf("attachments/remote.jpg"))

        val items = mediaItemDao.listByCapsuleIdSync("capsule_1")
        assertEquals("attachments/remote.jpg", items[0].remotePath)
    }

    @Test
    fun `applyInboundAttachmentRemotePathsIfNeeded skips already assigned paths`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/existing.jpg")

        manager.applyInboundAttachmentRemotePathsIfNeeded("capsule_1", listOf("attachments/existing.jpg"))

        val items = mediaItemDao.listByCapsuleIdSync("capsule_1")
        assertEquals("attachments/existing.jpg", items[0].remotePath)
    }

    // ---------------------------------------------------------------
    // capsuleAttachmentPathsForOutboundWikilinks
    // ---------------------------------------------------------------

    @Test
    fun `capsuleAttachmentPathsForOutboundWikilinks assigns new remote paths`() = runTest {
        insertNoteCapsule()
        manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")

        val paths = manager.capsuleAttachmentPathsForOutboundWikilinks("capsule_1")

        assertEquals(1, paths.size)
        assertTrue(paths[0].startsWith("attachments/"))
        assertTrue(paths[0].endsWith(".jpg"))
        val items = mediaItemDao.listByCapsuleIdSync("capsule_1")
        assertEquals(paths[0], items[0].remotePath)
    }

    @Test
    fun `capsuleAttachmentPathsForOutboundWikilinks reuses existing remote paths`() = runTest {
        insertNoteCapsule()
        val added = manager.addMedia("capsule_1", "file:///test.jpg", "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/existing.jpg")

        val paths = manager.capsuleAttachmentPathsForOutboundWikilinks("capsule_1")
        assertEquals(listOf("attachments/existing.jpg"), paths)
    }

    // ---------------------------------------------------------------
    // listAttachmentFilesForFnsSync
    // ---------------------------------------------------------------

    @Test
    fun `listAttachmentFilesForFnsSync returns path-file pairs`() = runTest {
        insertNoteCapsule("c1")
        val file = File(appFilesDir, "attachments/test.jpg")
        file.parentFile?.mkdirs()
        file.writeText("content")
        val added = manager.addMedia("c1", file.toURI().toString(), "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/test.jpg")

        val result = manager.listAttachmentFilesForFnsSync(listOf("c1"))
        assertEquals(1, result.size)
        assertEquals("attachments/test.jpg", result[0].first)
    }

    @Test
    fun `listAttachmentFilesForFnsSync returns empty for empty ids`() = runTest {
        val result = manager.listAttachmentFilesForFnsSync(emptyList())
        assertTrue(result.isEmpty())
    }

    // ---------------------------------------------------------------
    // deleteAppLocalAttachmentFileIfUnreferenced
    // ---------------------------------------------------------------

    @Test
    fun `deleteAppLocalAttachmentFileIfUnreferenced deletes file when unreferenced`() {
        insertNoteCapsule()
        val file = File(appFilesDir, "attachments/to_delete.jpg")
        file.parentFile?.mkdirs()
        file.writeText("content")
        assertTrue(file.exists())

        manager.deleteAppLocalAttachmentFileIfUnreferenced(file.toURI().toString())
        assertFalse(file.exists())
    }

    @Test
    fun `deleteAppLocalAttachmentFileIfUnreferenced skips deletion when still referenced`() {
        insertNoteCapsule()
        val file = File(appFilesDir, "attachments/referenced.jpg")
        file.parentFile?.mkdirs()
        file.writeText("content")

        val entity = CapsuleMediaItemEntity(
            capsuleId = "capsule_1",
            uri = file.toURI().toString(),
            mimeType = "image/jpeg",
            width = null,
            height = null,
            sizeBytes = null,
            sortOrder = 0,
            createdAt = 1000L,
            updatedAt = 1000L,
        )
        mediaItemDao.insertAll(listOf(entity))

        manager.deleteAppLocalAttachmentFileIfUnreferenced(file.toURI().toString())
        assertTrue("File should not be deleted if media row still references it", file.exists())
    }

    // ---------------------------------------------------------------
    // localAttachmentFileUnderAppFilesDir
    // ---------------------------------------------------------------

    @Test
    fun `localAttachmentFileUnderAppFilesDir returns null for non-file URI`() {
        assertNull(manager.localAttachmentFileUnderAppFilesDir("content://media/photo/1"))
    }

    @Test
    fun `localAttachmentFileUnderAppFilesDir returns null for non-existent file`() {
        val file = File(appFilesDir, "attachments/noexist.jpg")
        val uri = file.toURI().toString()
        assertNull(manager.localAttachmentFileUnderAppFilesDir(uri))
    }

    @Test
    fun `localAttachmentFileUnderAppFilesDir returns file for existing attachment`() {
        val file = File(appFilesDir, "attachments/test.png")
        file.parentFile?.mkdirs()
        file.writeText("content")

        val result = manager.localAttachmentFileUnderAppFilesDir(file.toURI().toString())
        assertNotNull("result should not be null for ${file.toURI()}", result)
        assertEquals(file.canonicalPath, result!!.canonicalPath)
    }

    // ---------------------------------------------------------------
    // listAllAttachmentFileMetasForInitialSync
    // ---------------------------------------------------------------

    @Test
    fun `listAllAttachmentFileMetasForInitialSync returns deduped entries`() = runTest {
        insertNoteCapsule("c1")
        val file = File(appFilesDir, "attachments/init.jpg")
        file.parentFile?.mkdirs()
        file.writeText("content")
        val added = manager.addMedia("c1", file.toURI().toString(), "image/jpeg")
        mediaItemDao.updateRemotePath(added.getOrThrow().id, "attachments/init.jpg")

        val result = manager.listAllAttachmentFileMetasForInitialSync()
        assertEquals(1, result.size)
        assertEquals("attachments/init.jpg", result[0].first)
    }
}
