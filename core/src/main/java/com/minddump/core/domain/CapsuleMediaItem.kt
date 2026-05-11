package com.minddump.core.domain

/**
 * @property uri 本地文件 URI（content:// 或 file://）。
 * @property remotePath 远端 vault 相对路径，格式为 `MindDump/attachments/{uuid}.{ext}`。
 *   同步到 JotBlock 时直接写入 [JotBlock.attachments]，Obsidian 端渲染为 `![[{remotePath}]]`。
 */
data class CapsuleMediaItem(
    val id: Long,
    val capsuleId: String,
    val uri: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val sizeBytes: Long?,
    val sortOrder: Int,
    val remotePath: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
) {
    val syncState: MediaSyncState get() = deriveMediaSyncState(uri, remotePath)
}

enum class MediaSyncState {
    PENDING_UPLOAD,
    DOWNLOADING,
    SYNCED,
}

fun deriveMediaSyncState(uri: String, remotePath: String?): MediaSyncState =
    when {
        uri.isNotBlank() -> MediaSyncState.SYNCED
        remotePath != null -> MediaSyncState.DOWNLOADING
        else -> MediaSyncState.PENDING_UPLOAD
    }

data class ActiveCapsuleFirstMedia(
    val uri: String,
    val remotePath: String?,
)
