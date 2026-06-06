package com.minddump.core.data.media

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StagedAttachment(
    val sha256: String,
    val relativePath: String,
    val fileUri: String,
    val mimeType: String,
    val sizeBytes: Long,
)

class AttachmentStore @Inject constructor(
    private val appFilesDir: File,
) {
    suspend fun stage(inputStream: InputStream, mimeType: String): Result<StagedAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val attachDir = File(appFilesDir, "attachments").apply { mkdirs() }

                val shaHex: String
                val sizeBytes: Long
                val data: ByteArray = inputStream.use { it.readBytes() }

                if (data.isEmpty()) throw IllegalStateException("empty_file")

                val digest = MessageDigest.getInstance("SHA-256")
                digest.update(data)
                shaHex = digest.digest().joinToString("") { "%02x".format(it) }
                sizeBytes = data.size.toLong()

                val ext = extensionForMime(mimeType)
                val filename = "$shaHex.$ext"
                val target = File(attachDir, filename)

                if (!target.isFile) {
                    target.outputStream().use { it.write(data) }
                }

                StagedAttachment(
                    sha256 = shaHex,
                    relativePath = "attachments/$filename",
                    fileUri = target.toURI().toString(),
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                )
            }
        }

    suspend fun stage(data: ByteArray, mimeType: String): Result<StagedAttachment> =
        stage(java.io.ByteArrayInputStream(data), mimeType)

    companion object {
        fun extensionForMime(mime: String): String = when {
            mime.startsWith("image/png") -> "png"
            mime.startsWith("image/webp") -> "webp"
            mime.startsWith("image/gif") -> "gif"
            mime.startsWith("image/jpeg") || mime.startsWith("image/jpg") -> "jpg"
            mime.startsWith("image/bmp") -> "bmp"
            mime.startsWith("video/") -> when {
                mime.contains("mp4") -> "mp4"
                mime.contains("webm") -> "webm"
                else -> "vid"
            }
            mime.startsWith("audio/") -> when {
                mime.contains("wav") || mime.contains("wave") -> "wav"
                mime.contains("mp3") || mime.contains("mpeg") -> "mp3"
                mime.contains("ogg") || mime.contains("opus") -> "ogg"
                else -> "aud"
            }
            else -> throw IllegalArgumentException("unsupported_mime:$mime")
        }
    }
}
