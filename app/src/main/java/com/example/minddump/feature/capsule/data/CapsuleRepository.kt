package com.example.minddump.feature.capsule.data

import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.FlashCapsuleDao
import com.example.minddump.feature.capsule.data.local.FlashCapsuleEntity
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.data.local.SyncStatusValues
import com.example.minddump.feature.capsule.domain.FlashCapsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CapsuleRepository(
    private val capsuleDao: FlashCapsuleDao,
) {
    fun observeActiveDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeActiveDesc().map { list -> list.map { it.toDomain() } }

    suspend fun getById(id: Long): FlashCapsule? = withContext(Dispatchers.IO) {
        capsuleDao.getById(id)?.toDomain()
    }

    suspend fun insertNew(
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
            ?: return@withContext Result.failure(EmptyCapsuleContentException())
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        try {
            val now = System.currentTimeMillis()
            val entity = FlashCapsuleEntity(
                id = 0,
                content = content,
                capsuleType = capsuleType,
                inputMethod = inputMethod,
                source = source,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                noteId = null,
                syncStatus = SyncStatusValues.LOCAL_ONLY,
            )
            Result.success(capsuleDao.insert(entity))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun softDeleteById(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = capsuleDao.softDelete(id = id, deletedAt = now, updatedAt = now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    /**
     * Insert or update a draft row (overlay debounce / idle save). Empty [rawContent] returns
     * [Result.success] with the current id and performs no write.
     */
    suspend fun upsertDraft(
        id: Long?,
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ): Result<Long?> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
        if (content == null) {
            return@withContext Result.success(id)
        }
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        if (!isKnownInputMethod(inputMethod)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_input_method:$inputMethod"))
        }
        try {
            if (id == null) {
                val now = System.currentTimeMillis()
                val entity = FlashCapsuleEntity(
                    id = 0,
                    content = content,
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    source = source,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                    noteId = null,
                    syncStatus = SyncStatusValues.LOCAL_ONLY,
                )
                Result.success(capsuleDao.insert(entity))
            } else {
                val existing = capsuleDao.getById(id)
                    ?: return@withContext Result.failure(CapsuleNotFoundException(id))
                val now = System.currentTimeMillis()
                val updated = existing.copy(
                    content = content,
                    capsuleType = capsuleType,
                    inputMethod = inputMethod,
                    updatedAt = now,
                )
                val rows = capsuleDao.update(updated)
                if (rows == 0) Result.failure(CapsuleNotFoundException(id))
                else Result.success(id)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateExisting(
        id: Long,
        rawContent: String,
        capsuleType: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val content = trimmedNonBlankContent(rawContent)
            ?: return@withContext Result.failure(EmptyCapsuleContentException())
        if (!isKnownCapsuleType(capsuleType)) {
            return@withContext Result.failure(IllegalArgumentException("unknown_capsule_type:$capsuleType"))
        }
        try {
            val existing = capsuleDao.getById(id)
                ?: return@withContext Result.failure(CapsuleNotFoundException(id))
            val now = System.currentTimeMillis()
            val updated = existing.copy(
                content = content,
                capsuleType = capsuleType,
                updatedAt = now,
            )
            val rows = capsuleDao.update(updated)
            if (rows == 0) Result.failure(CapsuleNotFoundException(id))
            else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteHardById(id: Long) = withContext(Dispatchers.IO) {
        capsuleDao.deleteById(id)
    }

    fun observeDeletedDesc(): Flow<List<FlashCapsule>> =
        capsuleDao.observeDeletedDesc().map { list -> list.map { it.toDomain() } }

    suspend fun restoreById(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val rows = capsuleDao.restore(id, now)
        if (rows == 0) Result.failure(CapsuleNotFoundException(id))
        else Result.success(Unit)
    }

    /** Permanently removes soft-deleted capsules whose [FlashCapsuleEntity.deletedAt] is older than cutoff. */
    suspend fun purgeSoftDeletedOlderThan(retentionMillis: Long): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionMillis
        capsuleDao.purgeSoftDeletedBefore(cutoff)
    }
}

private fun FlashCapsuleEntity.toDomain(): FlashCapsule = FlashCapsule(
    id = id,
    content = content,
    capsuleType = capsuleType,
    inputMethod = inputMethod,
    source = source,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    noteId = noteId,
    syncStatus = syncStatus,
)

private fun trimmedNonBlankContent(raw: String): String? {
    val t = raw.trim()
    return t.takeIf { it.isNotEmpty() }
}

private fun isKnownCapsuleType(value: String): Boolean =
    value == CapsuleTypeValues.RED ||
        value == CapsuleTypeValues.ORANGE ||
        value == CapsuleTypeValues.YELLOW ||
        value == CapsuleTypeValues.GREEN ||
        value == CapsuleTypeValues.BLUE ||
        value == CapsuleTypeValues.GRAY

private fun isKnownInputMethod(value: String): Boolean =
    value == InputMethodValues.VOICE ||
        value == InputMethodValues.MANUAL ||
        value == InputMethodValues.MIXED

class EmptyCapsuleContentException : Exception("empty_capsule_content")

class CapsuleNotFoundException(val capsuleId: Long) : Exception("capsule_not_found:$capsuleId")
