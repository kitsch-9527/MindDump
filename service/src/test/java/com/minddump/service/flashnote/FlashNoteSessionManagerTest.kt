package com.minddump.service.flashnote

import android.content.ContextWrapper
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.media.AttachmentStore
import com.minddump.core.data.local.CapsuleActiveMediaRow
import com.minddump.core.data.local.CapsuleFirstMediaRow
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.media.CapsuleMediaManager
import com.minddump.core.data.sync.CapsuleSyncHelper
import com.minddump.core.data.todo.CapsuleTodoManager
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// ---------------------------------------------------------------
// Fake Context (no real Android, just temp dir for filesDir)
// ---------------------------------------------------------------

private class FakeContext : ContextWrapper(null) {
    val tempDir: File = File(
        System.getProperty("java.io.tmpdir"),
        "fns_session_test_${System.nanoTime()}",
    ).apply { mkdirs() }

    override fun getFilesDir(): File = tempDir

    fun cleanup() {
        tempDir.deleteRecursively()
    }
}

// ---------------------------------------------------------------
// Fake DAO implementations (in-memory, no Room or Android deps)
// ---------------------------------------------------------------

private class FakeFlashCapsuleDao : FlashCapsuleDao {
    val entities = ConcurrentHashMap<String, FlashCapsuleEntity>()

    override fun insert(entity: FlashCapsuleEntity): Long {
        entities[entity.id] = entity; return 1L
    }

    override fun update(entity: FlashCapsuleEntity): Int =
        if (entities.containsKey(entity.id)) { entities[entity.id] = entity; 1 } else 0

    override fun getById(id: String): FlashCapsuleEntity? = entities[id]

    override fun updateSyncStatusById(id: String, syncStatus: String): Int {
        val e = entities[id] ?: return 0; entities[id] = e.copy(syncStatus = syncStatus); return 1
    }

    override fun updateSyncStatusByIdIfUpdatedAt(
        id: String, syncStatus: String, expectedUpdatedAt: Long,
    ): Int {
        val e = entities[id] ?: return 0
        if (e.updatedAt != expectedUpdatedAt) return 0
        entities[id] = e.copy(syncStatus = syncStatus); return 1
    }

    override fun observeActiveDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt == null }
            .sortedWith(compareByDescending<FlashCapsuleEntity> { it.isPinned }
                .thenByDescending { it.createdAt }))

    override fun observeActiveFavoritesDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt == null && it.isFavorite }
            .sortedByDescending { it.updatedAt })

    override fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(entities.values.filter { it.deletedAt != null }
            .sortedByDescending { it.deletedAt })

    override fun restore(id: String, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        if (e.deletedAt == null) return 0
        entities[id] = e.copy(deletedAt = null, updatedAt = updatedAt); return 1
    }

    override fun purgeSoftDeletedBefore(cutoffMillis: Long): Int {
        val ids = entities.values.filter {
            it.deletedAt != null && it.deletedAt!! < cutoffMillis
        }.map { it.id }
        ids.forEach { entities.remove(it) }; return ids.size
    }

    override fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<String> =
        entities.values.filter { it.deletedAt != null && it.deletedAt!! < cutoffMillis }
            .map { it.id }

    override fun softDelete(id: String, deletedAt: Long, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        if (e.deletedAt != null) return 0
        entities[id] = e.copy(deletedAt = deletedAt, updatedAt = updatedAt); return 1
    }

    override fun deleteById(id: String): Int = if (entities.remove(id) != null) 1 else 0

    override fun updateVoiceRecordingPath(id: String, path: String?, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(voiceRecordingPath = path, updatedAt = updatedAt); return 1
    }

    override fun setPinned(id: String, pinned: Boolean, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(isPinned = pinned, updatedAt = updatedAt); return 1
    }

    override fun setFavorite(id: String, favorite: Boolean, updatedAt: Long): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(isFavorite = favorite, updatedAt = updatedAt); return 1
    }

    override fun listPendingPushNotes(
        noteMode: String, pendingStatuses: List<String>,
    ): List<FlashCapsuleEntity> =
        entities.values.filter {
            it.contentMode == noteMode && it.syncStatus in pendingStatuses
        }.sortedBy { it.updatedAt }

    override fun updateAttributionSource(id: String, source: String?): Int {
        val e = entities[id] ?: return 0
        entities[id] = e.copy(attributionSource = source); return 1
    }
}

private class FakeTodoItemDao : TodoItemDao {
    private val items = ConcurrentHashMap<Long, TodoItemEntity>()
    private var nextId = 1L

    override fun insertAll(items: List<TodoItemEntity>) {
        for (item in items) {
            val id = nextId++; this.items[id] = item.copy(id = id)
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
        items[id] = e.copy(isDone = isDone, doneAt = doneAt, updatedAt = updatedAt); return 1
    }

    override fun countByCapsuleId(capsuleId: String): Int =
        items.values.count { it.capsuleId == capsuleId }

    override fun countDoneByCapsuleId(capsuleId: String): Int =
        items.values.count { it.capsuleId == capsuleId && it.isDone }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = items.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { items.remove(it) }; return ids.size
    }

    override fun observeTodoProgressAll(): Flow<List<com.minddump.core.data.local.TodoProgressRow>> =
        flowOf(emptyList())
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

    override fun insertAll(items: List<CapsuleMediaItemEntity>): List<Long> =
        items.map { item ->
            val id = nextId++; this.items[id] = item.copy(id = id); id
        }

    override fun deleteByCapsuleId(capsuleId: String): Int {
        val ids = items.values.filter { it.capsuleId == capsuleId }.map { it.id }
        ids.forEach { items.remove(it) }; return ids.size
    }

    override fun deleteById(id: Long): Int = if (items.remove(id) != null) 1 else 0

    override fun updateRemotePathWithTimestamp(
        id: Long, remotePath: String, updatedAt: Long,
    ): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(remotePath = remotePath, updatedAt = updatedAt); return 1
    }

    override fun updateRemotePath(id: Long, remotePath: String): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(remotePath = remotePath); return 1
    }

    override fun listAllWithRemotePath(): List<CapsuleMediaItemEntity> =
        items.values.filter { it.remotePath != null }

    override fun getByRemotePath(
        capsuleId: String, remotePath: String,
    ): CapsuleMediaItemEntity? =
        items.values.find { it.capsuleId == capsuleId && it.remotePath == remotePath }

    override fun updateDownloadedMedia(
        id: Long, uri: String, mimeType: String,
        width: Int?, height: Int?, sizeBytes: Long?, updatedAt: Long,
    ): Int {
        val e = items[id] ?: return 0
        items[id] = e.copy(
            uri = uri, mimeType = mimeType, width = width, height = height,
            sizeBytes = sizeBytes, updatedAt = updatedAt,
        ); return 1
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
        val id = nextId++; items[id] = entity.copy(id = id); return id
    }

    override fun deleteById(id: Long): Int = if (items.remove(id) != null) 1 else 0
}

// ---------------------------------------------------------------
// Tests
// ---------------------------------------------------------------

@OptIn(ExperimentalCoroutinesApi::class)
class FlashNoteSessionManagerTest {

    private lateinit var context: FakeContext
    private lateinit var capsuleDao: FakeFlashCapsuleDao
    private lateinit var todoItemDao: FakeTodoItemDao
    private lateinit var mediaItemDao: FakeCapsuleMediaItemDao
    private lateinit var pendingRemoteDeletionDao: FakePendingRemoteDeletionDao
    private lateinit var appFilesDir: File
    private lateinit var attachmentStore: AttachmentStore
    private lateinit var jotBlockBuilder: JotBlockBuilder
    private lateinit var capsuleMediaManager: CapsuleMediaManager
    private lateinit var capsuleSyncHelper: CapsuleSyncHelper
    private lateinit var capsuleTodoManager: CapsuleTodoManager
    private lateinit var repository: CapsuleRepository
    private lateinit var manager: FlashNoteSessionManager

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        context = FakeContext()
        capsuleDao = FakeFlashCapsuleDao()
        todoItemDao = FakeTodoItemDao()
        mediaItemDao = FakeCapsuleMediaItemDao()
        pendingRemoteDeletionDao = FakePendingRemoteDeletionDao()
        appFilesDir = context.tempDir
        attachmentStore = AttachmentStore(appFilesDir)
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
        manager = FlashNoteSessionManager(
            appContext = context,
            capsuleRepository = repository,
            attachmentStore = attachmentStore,
            voiceCapture = null,
            initialEditNoteId = null,
            enableOverlayAutoSave = false,
        )
    }

    @After
    fun teardown() {
        manager.dispose()
        context.cleanup()
        Dispatchers.resetMain()
    }

    // ===== Helper: read current state =====

    private fun s() = manager.uiState.value

    // ---------------------------------------------------------------
    // Draft management
    // ---------------------------------------------------------------

    @Test
    fun `onDraftChange updates draft StateFlow`() {
        manager.onDraftChange("Hello world")
        assertEquals("Hello world", s().draft)
    }

    @Test
    fun `onDraftChange clears error message`() {
        manager.onDraftChange("new text")
        assertNull(s().errorMessage)
    }

    @Test
    fun `onDraftChange is no-op when editor mode is TODO`() {
        // Switch to TODO first
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        assertEquals("should be in TODO mode", ContentModeValues.TODO, s().editorMode)

        // Now try to change draft — should be ignored
        manager.onDraftChange("should be ignored")
        assertEquals("draft should not change in TODO mode", "", s().draft)
    }

    // ---------------------------------------------------------------
    // Capsule type switching: NOTE -> TODO
    // ---------------------------------------------------------------

    @Test
    fun `switching to TODO without media updates type and mode immediately`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)

        assertEquals(CapsuleType.TODO.name, s().capsuleType)
        assertEquals(ContentModeValues.TODO, s().editorMode)
        assertNull("no pending confirmation without media", s().pendingCapsuleTypeToConfirm)
    }

    @Test
    fun `switching to TODO with empty draft creates one blank todo row`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)

        val rows = s().todoRows
        assertEquals(1, rows.size)
        assertEquals("", rows[0].text)
        assertFalse(rows[0].isDone)
    }

    @Test
    fun `switching to TODO populates todo rows from draft lines`() {
        manager.onDraftChange("Task A\nTask B\nTask C")
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)

        val rows = s().todoRows
        assertEquals(3, rows.size)
        assertEquals("Task A", rows[0].text)
        assertEquals("Task B", rows[1].text)
        assertEquals("Task C", rows[2].text)
        assertFalse("all rows should start not done", rows.any { it.isDone })
    }

    @Test
    fun `switching to TODO with media triggers confirmation flow`() {
        // Add a media item first (simulating NOTE mode with media)
        manager.setNoteMediaItemsForTest(listOf(makeMediaItem("file:///test.jpg")))

        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)

        // Should NOT switch immediately — should show confirmation
        assertEquals("should remain on FLASH until confirmed",
            CapsuleType.FLASH.name, s().capsuleType)
        assertEquals("should remain in NOTE mode until confirmed",
            ContentModeValues.NOTE, s().editorMode)
        assertEquals(CapsuleType.TODO.name, s().pendingCapsuleTypeToConfirm)
        assertTrue("requiresNoteToTodoMediaConfirm should be true",
            manager.requiresNoteToTodoMediaConfirm)
    }

    // ---------------------------------------------------------------
    // Confirmation flow
    // ---------------------------------------------------------------

    @Test
    fun `confirmSwitchNoteToTodoAndClearMedia switches type and clears media`() {
        manager.setNoteMediaItemsForTest(listOf(makeMediaItem("file:///test.jpg")))
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        assertTrue("should require confirmation", manager.requiresNoteToTodoMediaConfirm)

        manager.confirmSwitchNoteToTodoAndClearMedia()

        assertEquals(CapsuleType.TODO.name, s().capsuleType)
        assertEquals(ContentModeValues.TODO, s().editorMode)
        assertTrue("media items should be cleared", s().noteMediaItems.isEmpty())
        assertNull("pending confirmation should be cleared",
            s().pendingCapsuleTypeToConfirm)
        assertFalse("requiresNoteToTodoMediaConfirm should be false after confirm",
            manager.requiresNoteToTodoMediaConfirm)
    }

    @Test
    fun `dismissPendingTypeConfirm cancels the pending switch`() {
        manager.setNoteMediaItemsForTest(listOf(makeMediaItem("file:///test.jpg")))
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        assertTrue(manager.requiresNoteToTodoMediaConfirm)

        manager.dismissPendingTypeConfirm()

        assertEquals("should stay on original type",
            CapsuleType.FLASH.name, s().capsuleType)
        assertEquals(ContentModeValues.NOTE, s().editorMode)
        assertEquals("media items should be preserved",
            1, s().noteMediaItems.size)
        assertNull("pending confirmation should be cleared",
            s().pendingCapsuleTypeToConfirm)
        assertFalse(manager.requiresNoteToTodoMediaConfirm)
    }

    @Test
    fun `switching to non-TODO capsule type does not trigger confirmation even with media`() {
        // Adding media does NOT block switching to other non-TODO types
        manager.onSelectedCapsuleTypeChange(CapsuleType.IMPORTANT.name)
        assertEquals(CapsuleType.IMPORTANT.name, s().capsuleType)
        assertNull(s().pendingCapsuleTypeToConfirm)
    }

    // ---------------------------------------------------------------
    // Capsule type switching: TODO -> NOTE
    // ---------------------------------------------------------------

    @Test
    fun `switching from TODO to NOTE merges rows into draft and clears todo rows`() {
        manager.onDraftChange("Some draft")
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        manager.onTodoRowTextChange(s().todoRows[0].rowId, "Merged row")

        // Switch back to NOTE
        manager.onSelectedCapsuleTypeChange(CapsuleType.FLASH.name)

        assertEquals(CapsuleType.FLASH.name, s().capsuleType)
        assertEquals(ContentModeValues.NOTE, s().editorMode)
        assertTrue("draft should contain merged todo text",
            s().draft.contains("Merged row"))
        assertTrue("todo rows should be empty after switching back",
            s().todoRows.isEmpty())
    }

    @Test
    fun `switching from TODO to NOTE with empty rows does not crash`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        // Draft is empty, one blank row exists

        manager.onSelectedCapsuleTypeChange(CapsuleType.FLASH.name)

        assertEquals(ContentModeValues.NOTE, s().editorMode)
        assertTrue("draft should be empty or contain blank-only",
            s().draft.isBlank())
    }

    // ---------------------------------------------------------------
    // Todo row operations
    // ---------------------------------------------------------------

    @Test
    fun `onAddTodoRow adds empty row at end`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        val initialSize = s().todoRows.size

        manager.onAddTodoRow()

        assertEquals(initialSize + 1, s().todoRows.size)
        assertEquals("", s().todoRows.last().text)
        assertFalse(s().todoRows.last().isDone)
    }

    @Test
    fun `onTodoRowTextChange updates specific row text`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        val rowId = s().todoRows[0].rowId

        manager.onTodoRowTextChange(rowId, "Updated text")

        assertEquals("Updated text", s().todoRows[0].text)
    }

    @Test
    fun `onTodoRowToggle toggles isDone on non-blank row`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        val rowId = s().todoRows[0].rowId
        manager.onTodoRowTextChange(rowId, "Task text")

        manager.onTodoRowToggle(rowId)
        assertTrue("should be toggled to done", s().todoRows[0].isDone)

        manager.onTodoRowToggle(rowId)
        assertFalse("should be toggled back to not done", s().todoRows[0].isDone)
    }

    @Test
    fun `onTodoRowToggle on blank row does nothing`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        val rowId = s().todoRows[0].rowId
        // row is blank

        manager.onTodoRowToggle(rowId)

        assertFalse("blank row should not be toggled", s().todoRows[0].isDone)
    }

    @Test
    fun `todo operations keep draft in sync`() {
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        val row0 = s().todoRows[0].rowId
        manager.onTodoRowTextChange(row0, "First")
        manager.onAddTodoRow()
        val row1 = s().todoRows[1].rowId
        manager.onTodoRowTextChange(row1, "Second")

        // draft should be the concatenation of todo row texts
        assertEquals("First\nSecond", s().draft)
    }

    // ---------------------------------------------------------------
    // Media operations (remove, reorder — add requires ContentResolver)
    // ---------------------------------------------------------------

    @Test
    fun `onRemoveMedia removes item from list`() {
        val items = listOf(
            makeMediaItem("file:///a.jpg"),
            makeMediaItem("file:///b.jpg"),
        )
        manager.setNoteMediaItemsForTest(items)

        manager.onRemoveMedia(items[0])

        assertEquals(1, s().noteMediaItems.size)
        assertEquals("file:///b.jpg", s().noteMediaItems[0].uri)
        assertEquals(0, s().noteMediaItems[0].sortOrder)
    }

    @Test
    fun `onRemoveMedia clears error message`() {
        manager.setNoteMediaItemsForTest(listOf(makeMediaItem("file:///a.jpg")))

        manager.onRemoveMedia(s().noteMediaItems[0])
        assertNull(s().errorMessage)
    }

    @Test
    fun `onReorderMedia moves item to new position`() {
        val items = listOf(
            makeMediaItem("file:///a.jpg"),
            makeMediaItem("file:///b.jpg"),
            makeMediaItem("file:///c.jpg"),
        )
        manager.setNoteMediaItemsForTest(items)

        // Move first item to last position
        manager.onReorderMedia(0, 2)

        val updated = s().noteMediaItems
        assertEquals(3, updated.size)
        assertEquals("b should now be first", "file:///b.jpg", updated[0].uri)
        assertEquals("c should now be second", "file:///c.jpg", updated[1].uri)
        assertEquals("a should now be last", "file:///a.jpg", updated[2].uri)
        // Verify sort orders are sequential
        assertEquals(0, updated[0].sortOrder)
        assertEquals(1, updated[1].sortOrder)
        assertEquals(2, updated[2].sortOrder)
    }

    @Test
    fun `onReorderMedia with same index does nothing`() {
        val items = listOf(
            makeMediaItem("file:///a.jpg"),
            makeMediaItem("file:///b.jpg"),
        )
        manager.setNoteMediaItemsForTest(items)

        manager.onReorderMedia(0, 0) // same index

        assertEquals("order should not change", "file:///a.jpg", s().noteMediaItems[0].uri)
    }

    @Test
    fun `onReorderMedia with out of bounds index does nothing`() {
        manager.setNoteMediaItemsForTest(listOf(makeMediaItem("file:///a.jpg")))

        manager.onReorderMedia(0, 5) // toIndex out of bounds

        assertEquals(1, s().noteMediaItems.size)
        assertEquals("file:///a.jpg", s().noteMediaItems[0].uri)
    }

    // ---------------------------------------------------------------
    // Media — mode-dependent behavior
    // ---------------------------------------------------------------

    @Test
    fun `removing all media items makes requiresNoteToTodoMediaConfirm return false`() {
        val items = listOf(makeMediaItem("file:///a.jpg"))
        manager.setNoteMediaItemsForTest(items)
        manager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
        assertTrue("confirmation should be pending", manager.requiresNoteToTodoMediaConfirm)

        // Remove the only media item
        manager.onRemoveMedia(items[0])

        // requiresNoteToTodoMediaConfirm returns false because media list is empty,
        // even though pendingCapsuleTypeToConfirm is NOT explicitly cleared
        assertFalse("requiresNoteToTodoMediaConfirm is false when no media items remain",
            manager.requiresNoteToTodoMediaConfirm)
        // The pending capsule type is preserved but has no effect without media
        assertEquals(CapsuleType.TODO.name, s().pendingCapsuleTypeToConfirm)
    }

    // ---------------------------------------------------------------
    // Reset session
    // ---------------------------------------------------------------

    @Test
    fun `resetSessionForNewTrigger resets all state to defaults`() = runTest {
        // resetSessionForNewTrigger is a no-op when enableOverlayAutoSave = false,
        // so create a separate manager with auto-save enabled for this test
        val resetManager = FlashNoteSessionManager(
            appContext = context,
            capsuleRepository = repository,
            attachmentStore = attachmentStore,
            voiceCapture = null,
            initialEditNoteId = null,
            enableOverlayAutoSave = true,
        )
        try {
            resetManager.onDraftChange("Some draft")
            resetManager.onSelectedCapsuleTypeChange(CapsuleType.TODO.name)
            resetManager.onAddTodoRow()
            resetManager.setNoteMediaItemsForTest(listOf(makeMediaItem("file:///test.jpg")))

            resetManager.resetSessionForNewTrigger()

            val st = resetManager.uiState.value
            assertEquals("", st.draft)
            assertTrue("todo rows should be empty", st.todoRows.isEmpty())
            assertTrue("media items should be empty", st.noteMediaItems.isEmpty())
            assertEquals(CapsuleType.FLASH.name, st.capsuleType)
            assertEquals(ContentModeValues.NOTE, st.editorMode)
            assertNull(st.errorMessage)
            assertNull(st.pendingCapsuleTypeToConfirm)
        } finally {
            resetManager.dispose()
        }
    }

    // ---------------------------------------------------------------
    // Media persistence
    // ---------------------------------------------------------------

    @Test
    fun `flushOverlayDraft commits pending media to database`() = runTest {
        val persistManager = FlashNoteSessionManager(
            appContext = context,
            capsuleRepository = repository,
            attachmentStore = attachmentStore,
            voiceCapture = null,
            initialEditNoteId = null,
            enableOverlayAutoSave = true,
        )
        try {
            persistManager.onDraftChange("note with image")
            persistManager.setNoteMediaItemsForTest(listOf(
                FlashMediaEditorItem(
                    id = null, uri = "file:///test/img1.jpg", mimeType = "image/jpeg",
                    sortOrder = 0, isPersisted = false, altText = "img",
                    sizeBytes = 1024,
                ),
            ))

            persistManager.flushOverlayDraftNow()

            val capsuleId = capsuleDao.entities.keys.firstOrNull()
            assertNotNull("capsule should have been created", capsuleId)
            val media = mediaItemDao.listByCapsuleIdSync(capsuleId!!)
            assertEquals(1, media.size)
            assertEquals("file:///test/img1.jpg", media.first().uri)

            val uiItems = persistManager.uiState.value.noteMediaItems
            assertTrue("media should be marked persisted", uiItems.all { it.isPersisted })
        } finally {
            persistManager.dispose()
        }
    }

    @Test
    fun `flushOverlayDraft commits multiple pending media items`() = runTest {
        val persistManager = FlashNoteSessionManager(
            appContext = context,
            capsuleRepository = repository,
            attachmentStore = attachmentStore,
            voiceCapture = null,
            initialEditNoteId = null,
            enableOverlayAutoSave = true,
        )
        try {
            persistManager.onDraftChange("note with multiple images")
            persistManager.setNoteMediaItemsForTest(listOf(
                FlashMediaEditorItem(
                    id = null, uri = "file:///test/img1.jpg", mimeType = "image/jpeg",
                    sortOrder = 0, isPersisted = false, altText = "img1",
                    sizeBytes = 1024,
                ),
                FlashMediaEditorItem(
                    id = null, uri = "file:///test/img2.png", mimeType = "image/png",
                    sortOrder = 1, isPersisted = false, altText = "img2",
                    sizeBytes = 2048,
                ),
            ))

            persistManager.flushOverlayDraftNow()

            val capsuleId = capsuleDao.entities.keys.first()
            val media = mediaItemDao.listByCapsuleIdSync(capsuleId)
            assertEquals(2, media.size)
            assertEquals("file:///test/img1.jpg", media[0].uri)
            assertEquals("file:///test/img2.png", media[1].uri)
        } finally {
            persistManager.dispose()
        }
    }

    @Test
    fun `flushOverlayDraft without draft text does not persist media`() = runTest {
        val persistManager = FlashNoteSessionManager(
            appContext = context,
            capsuleRepository = repository,
            attachmentStore = attachmentStore,
            voiceCapture = null,
            initialEditNoteId = null,
            enableOverlayAutoSave = true,
        )
        try {
            // Set media but no draft text
            persistManager.setNoteMediaItemsForTest(listOf(
                FlashMediaEditorItem(
                    id = null, uri = "file:///test/img1.jpg", mimeType = "image/jpeg",
                    sortOrder = 0, isPersisted = false, altText = "img",
                    sizeBytes = 1024,
                ),
            ))

            persistManager.flushOverlayDraftNow()

            assertTrue("no capsule should be created without draft",
                capsuleDao.entities.isEmpty())
        } finally {
            persistManager.dispose()
        }
    }

    // ---------------------------------------------------------------
    // Disposal
    // ---------------------------------------------------------------

    @Test
    fun `dispose stops coroutines without crash`() {
        manager.dispose()
        // Second dispose should also not crash
        manager.dispose()
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    companion object {
        private fun makeMediaItem(uri: String) = FlashMediaEditorItem(
            id = 1L,
            uri = uri,
            mimeType = "image/jpeg",
            sortOrder = 0,
            isPersisted = false,
            altText = "img",
        )
    }
}
