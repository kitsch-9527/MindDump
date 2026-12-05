package com.example.minddump.feature.flashnote.data

import com.example.minddump.app.navigation.TRIGGER_SOURCE_CAPSULE_TOOLBAR
import com.example.minddump.app.navigation.TRIGGER_SOURCE_HOME_LIST
import com.example.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.example.minddump.app.navigation.TRIGGER_SOURCE_SYSTEM_SHARE
import com.example.minddump.app.navigation.TRIGGER_SOURCE_TILE
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.feature.flashnote.data.local.FlashNoteDao
import com.example.minddump.feature.flashnote.data.local.FlashNoteEntity
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class FlashNoteRepository(
    private val dao: FlashNoteDao
) {
    fun observeAllDesc(): Flow<List<FlashNoteItem>> =
        dao.observeAllDesc().map { list -> list.map { it.toItem() } }

    suspend fun getById(id: Long): FlashNoteItem? = withContext(Dispatchers.IO) {
        dao.getById(id)?.toItem()
    }

    suspend fun insertNew(rawContent: String, source: String): Result<Long> =
        withContext(Dispatchers.IO) {
            val content = trimmedNonBlankContent(rawContent)
                ?: return@withContext Result.failure(EmptyNoteContentException())
            try {
                val now = System.currentTimeMillis()
                val entity = FlashNoteEntity(
                    id = 0,
                    content = content,
                    source = source,
                    createdAt = now,
                    updatedAt = now
                )
                Result.success(dao.insert(entity))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteById(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun updateExisting(id: Long, rawContent: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val content = trimmedNonBlankContent(rawContent)
                ?: return@withContext Result.failure(EmptyNoteContentException())
            try {
                val existing = dao.getById(id)
                    ?: return@withContext Result.failure(NoteNotFoundException(id))
                val now = System.currentTimeMillis()
                val updated = existing.copy(
                    content = content,
                    updatedAt = now
                )
                val rows = dao.update(updated)
                if (rows == 0) Result.failure(NoteNotFoundException(id))
                else Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Insert or update a draft for overlay quick-capture. Empty [rawContent] does not insert and
     * does not update an existing row (caller keeps the last persisted id if any).
     */
    suspend fun upsertDraft(id: Long?, rawContent: String, source: String): Result<Long?> =
        withContext(Dispatchers.IO) {
            val content = trimmedNonBlankContent(rawContent)
            if (content == null) {
                return@withContext Result.success(id)
            }
            try {
                if (id == null) {
                    val now = System.currentTimeMillis()
                    val entity = FlashNoteEntity(
                        id = 0,
                        content = content,
                        source = source,
                        createdAt = now,
                        updatedAt = now
                    )
                    Result.success(dao.insert(entity))
                } else {
                    val existing = dao.getById(id)
                        ?: return@withContext Result.failure(NoteNotFoundException(id))
                    val now = System.currentTimeMillis()
                    val updated = existing.copy(
                        content = content,
                        updatedAt = now
                    )
                    val rows = dao.update(updated)
                    if (rows == 0) Result.failure(NoteNotFoundException(id))
                    else Result.success(id)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    companion object {
        fun navSourceToPersistedSource(navSourceKey: String): String =
            when (navSourceKey) {
                "volume_key" -> "volume_key_long_press"
                TRIGGER_SOURCE_HOME_LIST -> "manual"
                else -> navSourceKey
            }

        fun overlaySourceLabelToPersistedSource(label: String): String =
            when (label) {
                TRIGGER_SOURCE_VOLUME_KEY -> "volume_key_long_press"
                TRIGGER_SOURCE_TILE -> "tile"
                TRIGGER_SOURCE_NOTIFICATION -> "notification"
                TRIGGER_SOURCE_CAPSULE_TOOLBAR -> "capsule_toolbar"
                TRIGGER_SOURCE_SYSTEM_SHARE -> TRIGGER_SOURCE_SYSTEM_SHARE
                else -> "manual"
            }
    }
}

internal fun trimmedNonBlankContent(raw: String): String? {
    val t = raw.trim()
    return t.takeIf { it.isNotEmpty() }
}

private fun FlashNoteEntity.toItem(): FlashNoteItem = FlashNoteItem(
    id = id,
    content = content,
    source = source,
    createdAt = createdAt,
    updatedAt = updatedAt,
    capsuleType = null,
)

class EmptyNoteContentException : Exception("empty_note_content")

class NoteNotFoundException(val noteId: Long) : Exception("note_not_found:$noteId")
