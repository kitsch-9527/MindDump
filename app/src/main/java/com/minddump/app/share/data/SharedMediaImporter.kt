package com.minddump.app.share.data

import android.content.Context
import android.net.Uri
import com.minddump.app.share.isPlausibleFlashMediaUri
import com.minddump.core.data.MediaDraft
import com.minddump.core.data.media.AttachmentStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a shared content [Uri] into the unified [AttachmentStore] storage so the capsule
 * can read it without relying on short-lived share grants.
 */
internal class SharedMediaImporter(private val appContext: Context) {

    private val store = AttachmentStore(appFilesDir = appContext.filesDir)

    suspend fun importAsMediaDraft(uri: Uri, sortOrder: Int): Result<MediaDraft> =
        withContext(Dispatchers.IO) {
            if (!isPlausibleFlashMediaUri(uri.toString())) {
                return@withContext Result.failure(IllegalArgumentException("invalid_share_media_uri"))
            }
            val resolver = appContext.contentResolver
            val mime = resolver.getType(uri)?.takeIf { it.startsWith("image/") }
                ?: guessImageMimeFromUri(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("not_image_mime"))
            val input = resolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("openInputStream_null"))
            input.use { stream ->
                store.stage(stream, mime).map { staged ->
                    MediaDraft(
                        uri = staged.fileUri,
                        mimeType = staged.mimeType,
                        sizeBytes = staged.sizeBytes,
                        sortOrder = sortOrder,
                    )
                }
            }
        }

    private fun guessImageMimeFromUri(uri: Uri): String? {
        val seg = uri.lastPathSegment?.lowercase() ?: return null
        return when {
            seg.endsWith(".png") -> "image/png"
            seg.endsWith(".jpg") || seg.endsWith(".jpeg") -> "image/jpeg"
            seg.endsWith(".webp") -> "image/webp"
            seg.endsWith(".gif") -> "image/gif"
            else -> null
        }
    }
}
