package com.example.minddump.feature.share.data

import android.content.Context
import android.net.Uri
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.flashnote.ui.isPlausibleFlashMediaUri
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a shared content [Uri] into app-private storage so the capsule can read it later
 * without relying on short-lived share grants.
 */
internal class SharedMediaImporter(private val appContext: Context) {

    suspend fun importAsMediaDraft(uri: Uri, sortOrder: Int): Result<MediaDraft> =
        withContext(Dispatchers.IO) {
            if (!isPlausibleFlashMediaUri(uri.toString())) {
                return@withContext Result.failure(IllegalArgumentException("invalid_share_media_uri"))
            }
            val resolver = appContext.contentResolver
            val mime = resolver.getType(uri)?.takeIf { it.startsWith("image/") }
                ?: guessImageMime(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("unsupported_share_media_type"))
            val ext = extensionForMime(mime)
            val dir = File(appContext.filesDir, "shared_media").apply { mkdirs() }
            val out = File(
                dir,
                "share_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext",
            )
            runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("openInputStream_null")
            }.onFailure {
                out.delete()
                return@withContext Result.failure(it)
            }
            if (!out.isFile || out.length() == 0L) {
                out.delete()
                return@withContext Result.failure(IllegalStateException("empty_share_import"))
            }
            Result.success(
                MediaDraft(
                    id = null,
                    tempRef = "temp-${UUID.randomUUID()}",
                    uri = Uri.fromFile(out).toString(),
                    mimeType = mime,
                    sortOrder = sortOrder,
                ),
            )
        }

    private fun guessImageMime(uri: Uri): String? {
        val seg = uri.lastPathSegment ?: return null
        return when {
            seg.endsWith(".png", ignoreCase = true) -> "image/png"
            seg.endsWith(".jpg", ignoreCase = true) ||
                seg.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
            seg.endsWith(".webp", ignoreCase = true) -> "image/webp"
            seg.endsWith(".gif", ignoreCase = true) -> "image/gif"
            else -> null
        }
    }

    private fun extensionForMime(mime: String): String =
        when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> "img"
        }
}
