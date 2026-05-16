package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.domain.CapsuleMediaItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Use-cases for media attachment management (add, remove, delete).
 *
 * All methods are [suspend] functions; callers should bridge with [kotlinx.coroutines.runBlocking].
 * File I/O operations (copying, decoding base64) are handled at the bridge layer.
 */
@Singleton
class MediaUseCases @Inject constructor(
    private val capsuleRepository: CapsuleRepository,
) {

    companion object {
        /**
         * Guesses a file extension from a MIME type.
         */
        fun guessExtension(mimeType: String): String = when {
            mimeType.startsWith("image/") -> when {
                mimeType.contains("jpeg") || mimeType.contains("jpg") -> ".jpg"
                mimeType.contains("png") -> ".png"
                mimeType.contains("gif") -> ".gif"
                mimeType.contains("webp") -> ".webp"
                mimeType.contains("bmp") -> ".bmp"
                else -> ".img"
            }
            mimeType.startsWith("video/") -> when {
                mimeType.contains("mp4") -> ".mp4"
                mimeType.contains("webm") -> ".webm"
                mimeType.contains("3gpp") -> ".3gp"
                mimeType.contains("mkv") -> ".mkv"
                else -> ".vid"
            }
            mimeType.startsWith("audio/") -> when {
                mimeType.contains("mpeg") || mimeType.contains("mp3") -> ".mp3"
                mimeType.contains("wav") || mimeType.contains("wave") -> ".wav"
                mimeType.contains("ogg") || mimeType.contains("opus") -> ".ogg"
                mimeType.contains("aac") -> ".aac"
                mimeType.contains("flac") -> ".flac"
                else -> ".aud"
            }
            mimeType.contains("pdf") -> ".pdf"
            else -> ".bin"
        }
    }

    /**
     * Returns all media items for a capsule, ordered by sort order.
     */
    suspend fun getMediaItems(capsuleId: String): List<CapsuleMediaItem> =
        capsuleRepository.observeMediaItems(capsuleId).first()

    /**
     * Removes a media item by its database ID.
     */
    suspend fun removeMedia(mediaId: Long): Result<Unit> =
        capsuleRepository.removeMediaItem(mediaId)

    /**
     * Removes a media item by capsule ID and index within the capsule's media list.
     */
    suspend fun deleteMedia(capsuleId: String, mediaIndex: Int) {
        val items = capsuleRepository.observeMediaItems(capsuleId).first()
        if (mediaIndex in items.indices) {
            capsuleRepository.removeMediaItem(items[mediaIndex].id)
        }
    }

    /**
     * Adds a media record to a capsule. The file must already be copied to the app's
     * local storage before calling this method.
     *
     * Returns [Result.failure] with "capsule_not_found" if the capsule doesn't exist.
     */
    suspend fun addMedia(
        capsuleId: String,
        fileUri: String,
        mimeType: String,
        sizeBytes: Long? = null,
    ): Result<CapsuleMediaItem> {
        val capsule = capsuleRepository.getById(capsuleId)
            ?: return Result.failure(Exception("capsule_not_found"))
        return capsuleRepository.addMedia(capsuleId, fileUri, mimeType, sizeBytes)
    }
}
