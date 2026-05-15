package com.minddump.core.data.media

import com.minddump.core.data.CapsuleNotFoundException
import java.net.URI
import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.PendingRemoteDeletionEntity
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.data.updateSyncStatusForWrite
import com.minddump.core.domain.ActiveCapsuleFirstMedia
import com.minddump.core.domain.CapsuleMediaItem
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class CapsuleMediaManager @Inject constructor(
    private val capsuleDao: FlashCapsuleDao,
    private val mediaItemDao: CapsuleMediaItemDao,
    private val pendingRemoteDeletionDao: PendingRemoteDeletionDao,
    private val appFilesDir: File,
    private val jotBlockBuilder: JotBlockBuilder,
) {

    fun observeMediaItems(capsuleId: String): Flow<List<CapsuleMediaItem>> =
        mediaItemDao.observeByCapsuleId(capsuleId).map { rows -> rows.map { it.toDomain() } }

    fun observeActiveFirstMedia(): Flow<Map<String, ActiveCapsuleFirstMedia>> =
        mediaItemDao.observeFirstMediaForActiveCapsules().map { rows ->
            rows.associate {
                it.capsuleId to ActiveCapsuleFirstMedia(uri = it.uri, remotePath = it.remotePath)
            }
        }

    suspend fun addMedia(
        capsuleId: String,
        fileUri: String,
        mimeType: String,
        sizeBytes: Long? = null,
    ): Result<CapsuleMediaItem> = withContext(Dispatchers.IO) {
        val entity = capsuleDao.getById(capsuleId)
            ?: return@withContext Result.failure(CapsuleNotFoundException(capsuleId))
        if (entity.contentMode == ContentModeValues.TODO) {
            return@withContext Result.failure(IllegalStateException("todo_mode_media_not_supported"))
        }
        try {
            val now = System.currentTimeMillis()
            val existingItems = mediaItemDao.listByCapsuleIdSync(capsuleId)
            val nextSort = (existingItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val mediaEntity = CapsuleMediaItemEntity(
                capsuleId = capsuleId,
                uri = fileUri,
                mimeType = mimeType,
                width = null,
                height = null,
                sizeBytes = sizeBytes,
                sortOrder = nextSort,
                createdAt = now,
                updatedAt = now,
            )
            val ids = mediaItemDao.insertAll(listOf(mediaEntity))
            val createdId = ids.first()
            val created = mediaEntity.copy(id = createdId)
            capsuleDao.update(
                entity.copy(
                    updatedAt = now,
                    syncStatus = updateSyncStatusForWrite(entity.contentMode, entity.syncStatus),
                ),
            )
            Result.success(created.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listMediaItemsSync(capsuleId: String): List<CapsuleMediaItem> =
        withContext(Dispatchers.IO) {
            mediaItemDao.listByCapsuleIdSync(capsuleId).map { it.toDomain() }
        }

    suspend fun removeMediaItem(mediaId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val row = mediaItemDao.getById(mediaId)
            ?: return@withContext Result.failure(IllegalStateException("media_item_not_found:$mediaId"))
        val uri = row.uri
        try {
            row.remotePath?.trim()?.takeIf { it.isNotEmpty() }?.let { rp ->
                pendingRemoteDeletionDao.insert(
                    PendingRemoteDeletionEntity(remotePath = rp, createdAt = System.currentTimeMillis()),
                )
            }
            check(mediaItemDao.deleteById(mediaId) != 0) { "media_item_not_found:$mediaId" }
            capsuleDao.getById(row.capsuleId)?.let { cap ->
                capsuleDao.update(
                    cap.copy(
                        updatedAt = System.currentTimeMillis(),
                        syncStatus = updateSyncStatusForWrite(cap.contentMode, cap.syncStatus),
                    ),
                )
            }
            deleteAppLocalAttachmentFileIfUnreferenced(uri)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listAllMediaWithRemotePath(): List<CapsuleMediaItem> = withContext(Dispatchers.IO) {
        mediaItemDao.listAllWithRemotePath().map { it.toDomain() }
    }

    /** `(remotePath, file)` for every media row that has `remotePath` and whose local file resolves. */
    suspend fun listAttachmentFilesForFnsSync(
        capsuleIds: Collection<String>,
    ): List<Pair<String, File>> = withContext(Dispatchers.IO) {
        if (capsuleIds.isEmpty()) return@withContext emptyList()
        val out = LinkedHashMap<String, File>()
        for (capsuleId in capsuleIds) {
            for (row in mediaItemDao.listByCapsuleIdSync(capsuleId)) {
                val remotePath = row.remotePath?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val file = localAttachmentFileUnderAppFilesDir(row.uri) ?: continue
                out[remotePath] = file
            }
        }
        out.entries.map { it.toPair() }
    }

    /** `(remotePath, file)` for all media with remotePath, deduped by path. */
    suspend fun listAllAttachmentFileMetasForInitialSync(): List<Pair<String, File>> =
        withContext(Dispatchers.IO) {
            val rows = mediaItemDao.listAllWithRemotePath()
            val out = LinkedHashMap<String, File>()
            for (row in rows) {
                val remotePath = row.remotePath?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val file = localAttachmentFileUnderAppFilesDir(row.uri) ?: continue
                out[remotePath] = file
            }
            out.entries.map { it.toPair() }
        }

    /** Resolves vault-relative attachment path against [appFilesDir] if safe and present on disk. */
    fun localAttachmentFileForRemotePath(remotePath: String): File? {
        val rel = remotePath.trim().replace('\\', '/').trim('/')
        if (rel.isEmpty()) return null
        if (rel.contains("..") || rel.startsWith("/")) return null
        val base = appFilesDir.canonicalFile
        val target = File(appFilesDir, rel).canonicalFile
        val basePath = base.path
        val targetPath = target.path
        if (targetPath != basePath && !targetPath.startsWith(basePath + File.separator)) return null
        return target.takeIf { it.isFile }
    }

    /** Looks up a media item by remote path for a specific capsule. */
    suspend fun getMediaByRemotePath(capsuleId: String, remotePath: String): CapsuleMediaItem? = withContext(Dispatchers.IO) {
        mediaItemDao.getByRemotePath(capsuleId, remotePath)?.toDomain()
    }

    /** Inserts a placeholder media item for a pending download. */
    suspend fun insertPlaceholderMedia(
        capsuleId: String,
        remotePath: String,
        mime: String,
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingItems = mediaItemDao.listByCapsuleIdSync(capsuleId)
        val nextSort = (existingItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
        mediaItemDao.insertAll(
            listOf(
                CapsuleMediaItemEntity(
                    capsuleId = capsuleId,
                    uri = "",
                    mimeType = mime,
                    width = null,
                    height = null,
                    sizeBytes = null,
                    sortOrder = nextSort,
                    createdAt = now,
                    updatedAt = now,
                    remotePath = remotePath,
                ),
            ),
        )
    }

    /** Updates a media item after it has been downloaded. */
    suspend fun updateMediaAfterDownload(
        capsuleId: String,
        remotePath: String,
        localFile: File,
        mimeType: String,
        width: Int?,
        height: Int?,
        sizeBytes: Long,
    ) = withContext(Dispatchers.IO) {
        val row = mediaItemDao.getByRemotePath(capsuleId, remotePath) ?: return@withContext
        val uri = localFile.toURI().toString()
        val now = System.currentTimeMillis()
        mediaItemDao.updateDownloadedMedia(
            id = row.id,
            uri = uri,
            mimeType = mimeType,
            width = width,
            height = height,
            sizeBytes = sizeBytes,
            updatedAt = now,
        )
    }

    /**
     * Aligns local media rows with the attachment list from a remote jot block.
     *
     * For each [attachments] path: if the capsule already has a media row with that
     * [remotePath], skip. Otherwise, find a media row without a remotePath and assign it.
     */
    suspend fun applyInboundAttachmentRemotePathsIfNeeded(
        capsuleId: String,
        attachments: List<String>,
        now: Long = System.currentTimeMillis(),
    ): Unit = withContext(Dispatchers.IO) {
        for (attachPath in attachments) {
            val existing = mediaItemDao.getByRemotePath(capsuleId, attachPath)
            if (existing != null) continue
            val withoutRemotePath = mediaItemDao.listByCapsuleIdSync(capsuleId)
                .firstOrNull { it.remotePath.isNullOrBlank() }
            if (withoutRemotePath != null) {
                mediaItemDao.updateRemotePathWithTimestamp(
                    withoutRemotePath.id,
                    attachPath,
                    now,
                )
            }
        }
    }

    /**
     * Generates outbound attachment remote paths for all media items of a capsule.
     *
     * Media items without a [remotePath] are assigned a vault-relative path
     * (`attachments/{uuid}.{ext}`) using [mimeTypeToOutboundExt] and persisted.
     */
    suspend fun capsuleAttachmentPathsForOutboundWikilinks(
        capsuleId: String,
    ): List<String> = withContext(Dispatchers.IO) {
        val mediaItems = mediaItemDao.listByCapsuleIdSync(capsuleId)
        val paths = mutableListOf<String>()
        for (item in mediaItems) {
            if (item.remotePath.isNullOrBlank()) {
                val ext = jotBlockBuilder.mimeTypeToOutboundExt(item.mimeType)
                val uniqueName = UUID.randomUUID().toString()
                val relPath = "attachments/$uniqueName$ext"
                mediaItemDao.updateRemotePath(item.id, relPath)
                paths.add(relPath)
            } else {
                paths.add(item.remotePath)
            }
        }
        paths
    }

    /** Deletes the local file for [uriString] if no other media row references it. */
    fun deleteAppLocalAttachmentFileIfUnreferenced(uriString: String) {
        val file = localAttachmentFileUnderAppFilesDir(uriString) ?: return
        if (mediaItemDao.countByUri(uriString) != 0) return
        runCatching { file.delete() }
    }

    /** Resolves a `file://` URI under [appFilesDir]/attachments/ and returns the [File] if present on disk. */
    fun localAttachmentFileUnderAppFilesDir(uriString: String): File? {
        val rel = relativeUriFilePathUnderAttachmentDir(uriString) ?: return null
        val base = appFilesDir.canonicalFile
        val target = File(appFilesDir, rel).canonicalFile
        val basePath = base.path
        val targetPath = target.path
        if (targetPath != basePath && !targetPath.startsWith(basePath + File.separator)) return null
        return target.takeIf { it.isFile }
    }

    private fun relativeUriFilePathUnderAttachmentDir(uriString: String): String? {
        val u = uriString.trim()
        if (u.isEmpty()) return null
        val parsed = try {
            URI(u)
        } catch (_: Exception) {
            return null
        }
        if (parsed.scheme != "file") return null
        val path = parsed.path ?: return null
        val base = appFilesDir.canonicalFile
        val attachmentsRoot = File(base, "attachments").canonicalFile
        val target = File(path).canonicalFile
        val rootPath = attachmentsRoot.path
        val targetPath = target.path
        if (targetPath != rootPath && !targetPath.startsWith(rootPath + File.separator)) return null
        return base.toPath().relativize(target.toPath()).toString().replace(File.separatorChar, '/')
    }
}

private fun CapsuleMediaItemEntity.toDomain(): CapsuleMediaItem = CapsuleMediaItem(
    id = id,
    capsuleId = capsuleId,
    uri = uri,
    mimeType = mimeType,
    width = width,
    height = height,
    sizeBytes = sizeBytes,
    sortOrder = sortOrder,
    remotePath = remotePath,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
