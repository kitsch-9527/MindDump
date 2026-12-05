package com.example.minddump.feature.share.data

import android.content.Context
import android.net.Uri
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.flashnote.ui.isPlausibleFlashMediaUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a shared content [Uri] into app-private [AttachmentLocalStore] storage so the capsule
 * can read it without relying on short-lived share grants.
 */
internal class SharedMediaImporter(private val appContext: Context) {

    private val store = AttachmentLocalStore(appContext)

    suspend fun importAsMediaDraft(uri: Uri, sortOrder: Int): Result<MediaDraft> =
        withContext(Dispatchers.IO) {
            if (!isPlausibleFlashMediaUri(uri.toString())) {
                return@withContext Result.failure(IllegalArgumentException("invalid_share_media_uri"))
            }
            store.importFromUri(uri).map { a ->
                MediaDraft(
                    id = null,
                    tempRef = a.relativePath,
                    uri = a.fileUri,
                    mimeType = a.mimeType,
                    sizeBytes = a.sizeBytes,
                    sortOrder = sortOrder,
                )
            }
        }
}
