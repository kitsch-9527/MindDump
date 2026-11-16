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
                // 先校验 mime：不支持的格式在创建临时文件前就失败
                val originalExt = extensionForMime(mimeType)
                val isHeif = mimeType.startsWith("image/heic") || mimeType.startsWith("image/heif")
                val temp = File.createTempFile("stage-", ".tmp", attachDir)
                var converted: File? = null
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    var rawSize = 0L
                    // 流式落盘 + 增量摘要：相册多选大图不再整文件进内存（避免 OOM）
                    inputStream.use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                                rawSize += read
                            }
                        }
                    }
                    if (rawSize == 0L) throw IllegalStateException("empty_file")

                    var effectiveMime = mimeType
                    var effectiveExt = originalExt
                    var storedFile = temp
                    var storedDigest = digest.digest()
                    var storedSize = rawSize

                    // WebView/Chromium 不能直接渲染 HEIC/HEIF：入库前统一转 JPEG，
                    // 保证 SPA 内联图片与附件库文件是同一份可直接解码的本地文件。
                    if (isHeif) {
                        converted = File.createTempFile("conv-", ".jpg", attachDir)
                        if (!ImageNormalizer.normalizeToJpeg(temp, converted)) {
                            throw IllegalStateException("image_decode_failed:$mimeType")
                        }
                        val (jpegDigest, jpegSize) = hashFile(converted)
                        storedFile = converted
                        storedDigest = jpegDigest
                        storedSize = jpegSize
                        effectiveMime = "image/jpeg"
                        effectiveExt = "jpg"
                    }

                    val shaHex = storedDigest.joinToString("") { "%02x".format(it) }
                    val filename = "$shaHex.$effectiveExt"
                    val target = File(attachDir, filename)
                    if (target.isFile) {
                        storedFile.delete()
                    } else if (!storedFile.renameTo(target)) {
                        // 极少数并发/文件系统场景 rename 失败，回退复制
                        storedFile.copyTo(target, overwrite = true)
                        storedFile.delete()
                    }
                    // 转码路径下原始临时文件仍需清理
                    if (storedFile.absolutePath != temp.absolutePath) temp.delete()

                    StagedAttachment(
                        sha256 = shaHex,
                        relativePath = "attachments/$filename",
                        fileUri = target.toURI().toString(),
                        mimeType = effectiveMime,
                        sizeBytes = storedSize,
                    )
                } catch (t: Throwable) {
                    temp.delete()
                    converted?.delete()
                    throw t
                }
            }
        }

    /** 计算文件 SHA-256 与字节数（HEIC 转码后需要重新摘要）。 */
    private fun hashFile(file: File): Pair<ByteArray, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                digest.update(buffer, 0, read)
                size += read
            }
        }
        return digest.digest() to size
    }

    suspend fun stage(data: ByteArray, mimeType: String): Result<StagedAttachment> =
        stage(java.io.ByteArrayInputStream(data), mimeType)

    companion object {
        fun extensionForMime(mime: String): String = when {
            mime.startsWith("image/png") -> "png"
            mime.startsWith("image/webp") -> "webp"
            mime.startsWith("image/gif") -> "gif"
            mime.startsWith("image/jpeg") || mime.startsWith("image/jpg") -> "jpg"
            mime.startsWith("image/heic") -> "heic"
            mime.startsWith("image/heif") -> "heif"
            mime.startsWith("image/avif") -> "avif"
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
