package com.minddump.core.sync.core

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.local.CapsuleActiveMediaRow
import com.minddump.core.data.local.CapsuleFirstMediaRow
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoItemEntity
import com.minddump.core.data.local.TodoProgressRow
import com.minddump.core.data.media.CapsuleMediaManager
import com.minddump.core.data.sync.CapsuleSyncHelper
import com.minddump.core.data.todo.CapsuleTodoManager
import com.minddump.core.settings.FnsSyncMode
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.sync.ws.FnsWebSocketTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------
// Reusable test DAO implementations — use InMemory* prefix to avoid
// conflicting with private Fake* classes in FnsSyncOrchestratorTest.kt.
// ---------------------------------------------------------------

class InMemFlashCapsuleDao : FlashCapsuleDao {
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
        flowOf(
            entities.values.toList().filter { it.deletedAt == null }
                .sortedWith(
                    compareByDescending<FlashCapsuleEntity> { it.isPinned }
                        .thenByDescending { it.createdAt },
                ),
        )

    override fun observeActiveFavoritesDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(emptyList())

    override fun observeDeletedDesc(): Flow<List<FlashCapsuleEntity>> =
        flowOf(emptyList())

    override fun restore(id: String, updatedAt: Long): Int = 0
    override fun purgeSoftDeletedBefore(cutoffMillis: Long): Int = 0
    override fun listIdsSoftDeletedBefore(cutoffMillis: Long): List<String> = emptyList()
    override fun softDelete(id: String, deletedAt: Long, updatedAt: Long): Int = 0
    override fun deleteById(id: String): Int = if (entities.remove(id) != null) 1 else 0
    override fun updateVoiceRecordingPath(id: String, path: String?, updatedAt: Long): Int = 0
    override fun setPinned(id: String, pinned: Boolean, updatedAt: Long): Int = 0
    override fun setFavorite(id: String, favorite: Boolean, updatedAt: Long): Int = 0

    override fun listPendingPushNotes(
        noteMode: String,
        pendingStatuses: List<String>,
    ): List<FlashCapsuleEntity> =
        entities.values.filter {
            it.contentMode == noteMode && it.syncStatus in pendingStatuses
        }.sortedBy { it.updatedAt }

    override fun updateAttributionSource(id: String, source: String?): Int = 0
}

class InMemTodoItemDao : TodoItemDao {
    private val items = ConcurrentHashMap<Long, TodoItemEntity>()
    private var nextId = 1L

    override fun insertAll(items: List<TodoItemEntity>) {
        for (item in items) {
            val id = nextId++
            this.items[id] = item.copy(id = id)
        }
    }

    override fun observeByCapsuleId(capsuleId: String): Flow<List<TodoItemEntity>> =
        flowOf(
            items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder },
        )

    override fun listByCapsuleIdSync(capsuleId: String): List<TodoItemEntity> =
        items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder }

    override fun observeTodoItemsForActiveTodoCapsules(): Flow<List<TodoItemEntity>> =
        flowOf(items.values.toList())

    override fun updateDone(
        id: Long,
        isDone: Boolean,
        doneAt: Long?,
        updatedAt: Long,
    ): Int {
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

class InMemCapsuleMediaItemDao : CapsuleMediaItemDao {
    val items = ConcurrentHashMap<Long, CapsuleMediaItemEntity>()
    var nextId = 1L

    override fun observeByCapsuleId(capsuleId: String): Flow<List<CapsuleMediaItemEntity>> =
        flowOf(
            items.values.filter { it.capsuleId == capsuleId }.sortedBy { it.sortOrder },
        )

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

class InMemPendingRemoteDeletionDao : PendingRemoteDeletionDao {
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
// Test helper functions
// ---------------------------------------------------------------

fun createTestRepository(appFilesDir: File): CapsuleRepository {
    val capsuleDao = InMemFlashCapsuleDao()
    val todoItemDao = InMemTodoItemDao()
    val mediaItemDao = InMemCapsuleMediaItemDao()
    val pendingRemoteDeletionDao = InMemPendingRemoteDeletionDao()
    val jotBlockBuilder = JotBlockBuilder()
    val capsuleMediaManager =
        CapsuleMediaManager(
            capsuleDao = capsuleDao,
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
            jotBlockBuilder = jotBlockBuilder,
        )
    val capsuleSyncHelper =
        CapsuleSyncHelper(
            capsuleDao = capsuleDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        )
    val capsuleTodoManager =
        CapsuleTodoManager(
            todoItemDao = todoItemDao,
            capsuleDao = capsuleDao,
        )
    return CapsuleRepository(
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

fun createTestWsTransport(): FnsWebSocketTransport =
    FnsWebSocketTransport(OkHttpClient.Builder().build())

fun createTestSettings(): TriggerSettings = TriggerSettings(
    enableFnsSync = true,
    fnsServerUrl = "ws://localhost:8080",
    fnsVault = "test-vault",
    fnsToken = "test-token",
    fnsClientDeviceName = "test-device",
    notePathPrefix = "Jots/Test",
    multiFileFormat = "mindump-{date}.md",
    syncMode = FnsSyncMode.REALTIME_WS,
)
