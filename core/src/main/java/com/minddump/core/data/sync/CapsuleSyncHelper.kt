package com.minddump.core.data.sync

import com.minddump.core.data.toDomain
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.domain.FlashCapsule
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class CapsuleSyncHelper @Inject constructor(
    private val capsuleDao: FlashCapsuleDao,
    private val pendingRemoteDeletionDao: PendingRemoteDeletionDao,
) {

    suspend fun listPendingPushNoteCapsules(
        includeStaleLocalOnlyNotes: Boolean = false,
    ): List<FlashCapsule> = withContext(Dispatchers.IO) {
        val statuses = buildList {
            add(SyncStatusValues.PENDING_PUSH)
            add(SyncStatusValues.SYNC_FAILED)
            if (includeStaleLocalOnlyNotes) {
                add(SyncStatusValues.LOCAL_ONLY)
            }
        }
        capsuleDao.listPendingPushNotes(
            noteMode = ContentModeValues.NOTE,
            pendingStatuses = statuses,
        ).map { it.toDomain() }
    }

    suspend fun updateSyncStatus(id: String, status: String): Unit = withContext(Dispatchers.IO) {
        capsuleDao.updateSyncStatusById(id, status)
    }

    suspend fun updateSyncStatusIfUpdatedAt(
        id: String,
        status: String,
        expectedUpdatedAt: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        capsuleDao.updateSyncStatusByIdIfUpdatedAt(id, status, expectedUpdatedAt) > 0
    }

    suspend fun markNoteSyncedAfterPushIfUpdatedAt(
        id: String,
        expectedUpdatedAt: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = capsuleDao.getById(id) ?: return@withContext false
        if (existing.contentMode != ContentModeValues.NOTE) return@withContext false
        if (existing.updatedAt != expectedUpdatedAt) return@withContext false
        capsuleDao.update(existing.copy(syncStatus = SyncStatusValues.SYNCED)) > 0
    }

    suspend fun listPendingRemoteDeletions(): List<PendingRemoteDeletionEntity> =
        withContext(Dispatchers.IO) { pendingRemoteDeletionDao.listAll() }

    suspend fun deletePendingRemoteDeletion(id: Long): Unit =
        withContext(Dispatchers.IO) { pendingRemoteDeletionDao.deleteById(id) }

    /**
     * After a successful note push, if attachment upload did not fully succeed, roll NOTE capsules
     * back from [SyncStatusValues.SYNCED] to [SyncStatusValues.PENDING_PUSH] so the next sync
     * retries uploads.
     */
    suspend fun markPendingPushAfterAttachmentUploadFailure(
        capsuleIds: Collection<String>,
    ): Unit = withContext(Dispatchers.IO) {
        if (capsuleIds.isEmpty()) return@withContext
        for (id in capsuleIds) {
            val row = capsuleDao.getById(id) ?: continue
            if (row.deletedAt != null) continue
            if (row.contentMode != ContentModeValues.NOTE) continue
            if (row.syncStatus != SyncStatusValues.SYNCED) continue
            capsuleDao.update(row.copy(syncStatus = SyncStatusValues.PENDING_PUSH))
        }
    }
}
