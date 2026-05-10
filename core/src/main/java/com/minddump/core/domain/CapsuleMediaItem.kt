package com.minddump.core.domain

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
