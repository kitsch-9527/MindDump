package com.example.minddump.feature.share.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Copies picked/shared images into app-private [Context.getFilesDir]/attachments/yyyy/MM/
 * with deduplication by SHA-256 of file bytes.
 */
internal class AttachmentLocalStore(private val appContext: Context) {

    data class LocalAttachment(
        /** Relative to app files root, e.g. `attachments/2026/04/<hash>.<ext>`. */
        val relativePath: String,
        val fileUri: String,
        val mimeType: String,
        val sizeBytes: Long,
    )

    /**
     * Imports an image from [sourceUri]. Only MIME types in the `image/…` family are accepted.
     */
    fun importFromUri(sourceUri: Uri): kotlin.Result<LocalAttachment> = runCatching {
        val resolver = appContext.contentResolver
        val mime = resolver.getType(sourceUri)?.takeIf { it.startsWith("image/") }
            ?: guessImageMimeFromUri(sourceUri)
            ?: throw IllegalArgumentException("not_image_mime")
        val ext = extensionForMime(mime)
        val input: InputStream =
            resolver.openInputStream(sourceUri) ?: throw IllegalStateException("openInputStream_null")
        val digest = MessageDigest.getInstance("SHA-256")
        val (shaHex, sizeBytes) = input.use { ins ->
            val buffer = ByteArray(8192)
            var total = 0L
            var read: Int
            while (ins.read(buffer).also { read = it } != -1) {
                total += read
                if (read > 0) {
                    digest.update(buffer, 0, read)
                }
            }
            val hash = digest.digest()
            val hex = hash.joinToString("") { b -> "%02x".format(b) } to total
            hex
        }
        if (sizeBytes == 0L) {
            throw IllegalStateException("empty_source")
        }
        val now = Instant.ofEpochMilli(System.currentTimeMillis())
        val z = now.atZone(ZoneId.systemDefault())
        val year = z.year
        val monthPadded = String.format(Locale.ROOT, "%02d", z.monthValue)
        val relPath = "attachments/$year/$monthPadded/$shaHex.$ext"
        val targetDir = File(appContext.filesDir, "attachments/$year/$monthPadded").apply { mkdirs() }
        val target = File(targetDir, "$shaHex.$ext")
        if (!target.isFile) {
            resolver.openInputStream(sourceUri)?.use { ins ->
                target.outputStream().use { out -> ins.copyTo(out) }
            } ?: throw IllegalStateException("openInputStream_copy_null")
            if (target.length() == 0L) {
                target.delete()
                throw IllegalStateException("empty_after_copy")
            }
        }
        val size = target.length()
        if (size == 0L) {
            throw IllegalStateException("empty_file")
        }
        LocalAttachment(
            relativePath = relPath,
            fileUri = Uri.fromFile(target).toString(),
            mimeType = mime,
            sizeBytes = size,
        )
    }

    private fun guessImageMimeFromUri(uri: Uri): String? {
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
