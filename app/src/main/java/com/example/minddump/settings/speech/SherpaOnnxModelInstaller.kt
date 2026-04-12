package com.example.minddump.settings.speech

import android.content.Context
import android.content.res.AssetFileDescriptor
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

internal object SherpaOnnxModelInstaller {

    private const val IO_BUFFER_SIZE = 64 * 1024

    /** [onProgressPercent] special values for [com.example.minddump.settings.speech] UI. */
    const val PROGRESS_INDETERMINATE_DOWNLOAD = -1
    const val PROGRESS_EXTRACTING = -2

    /** Streaming Zipformer transducer, Chinese + English mixed (see sherpa-onnx ASR model list). */
    const val MODEL_DIR_NAME = "sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16"
    /**
     * Place the model archive at:
     * app/src/main/assets/models/sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16.tar.bz2
     */
    private const val BUNDLED_MODEL_ASSET_PATH =
        "models/sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16.tar.bz2"
    private const val MODEL_ARCHIVE =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
            "sherpa-onnx-streaming-zipformer-small-bilingual-zh-en-2023-02-16.tar.bz2"

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "sherpa_onnx_models/$MODEL_DIR_NAME")

    private data class RequiredModelFile(
        val name: String,
        val minBytes: Long,
    )

    private val requiredModelFiles = listOf(
        // Protect against partial extraction/download being treated as "installed".
        RequiredModelFile("encoder-epoch-99-avg-1.int8.onnx", 10L * 1024 * 1024),
        RequiredModelFile("decoder-epoch-99-avg-1.onnx", 1L * 1024 * 1024),
        RequiredModelFile("joiner-epoch-99-avg-1.int8.onnx", 512L * 1024),
        RequiredModelFile("tokens.txt", 1024L),
    )

    fun isModelInstalled(context: Context): Boolean {
        val dir = modelDirectory(context)
        return isModelDirectoryComplete(dir)
    }

    /**
     * `true` if the APK includes the model archive under assets.
     * Uses [AssetManager.openFd] when the file is stored uncompressed in the APK; otherwise falls back to
     * [AssetManager.open] (openFd fails for deflated assets — that previously forced a bogus "download" path).
     */
    fun hasBundledModelArchive(context: Context): Boolean =
        runCatching { context.assets.openFd(BUNDLED_MODEL_ASSET_PATH).use { } }.isSuccess ||
            runCatching { context.assets.open(BUNDLED_MODEL_ASSET_PATH).use { } }.isSuccess

    suspend fun downloadAndExtract(
        context: Context,
        onProgressPercent: (Int) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val destDir = modelDirectory(context)
        val modelsRoot = context.filesDir.resolve("sherpa_onnx_models")
        if (isModelInstalled(context)) {
            return@withContext Result.success(Unit)
        }
        modelsRoot.mkdirs()
        val archiveFile = File(context.cacheDir, "sherpa_streaming_bilingual_zh_en.tar.bz2")
        val tempExtractRoot = context.cacheDir.resolve("sherpa_extract_tmp_${System.currentTimeMillis()}")
        try {
            runCatching {
                if (archiveFile.exists()) archiveFile.delete()
                if (tempExtractRoot.exists()) tempExtractRoot.deleteRecursively()
            }

            val bundledFd = runCatching { context.assets.openFd(BUNDLED_MODEL_ASSET_PATH) }.getOrNull()
            val bundledStream: InputStream? =
                if (bundledFd != null) null
                else runCatching { context.assets.open(BUNDLED_MODEL_ASSET_PATH) }.getOrNull()
            if (bundledFd == null && bundledStream == null) {
                val uri = URI(MODEL_ARCHIVE)
                val conn = (uri.toURL().openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 30_000
                    readTimeout = 1_800_000
                    requestMethod = "GET"
                }
                conn.connect()
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    return@withContext Result.failure(
                        IllegalStateException("HTTP $code when downloading Sherpa model"),
                    )
                }
                val total = conn.contentLength.takeIf { it > 0 } ?: -1
                if (total <= 0) {
                    onProgressPercent(PROGRESS_INDETERMINATE_DOWNLOAD)
                }
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(archiveFile).use { output ->
                        val buf = ByteArray(IO_BUFFER_SIZE)
                        var read = input.read(buf)
                        var done = 0L
                        var lastReported = -1
                        while (read >= 0) {
                            if (read > 0) {
                                output.write(buf, 0, read)
                                done += read
                                if (total > 0) {
                                    val pct = ((done * 100L) / total).toInt().coerceIn(0, 99)
                                    if (pct != lastReported) {
                                        lastReported = pct
                                        onProgressPercent(pct)
                                    }
                                }
                            }
                            read = input.read(buf)
                        }
                    }
                }
                conn.disconnect()
            }
            onProgressPercent(PROGRESS_EXTRACTING)
            when {
                bundledFd != null -> {
                    bundledFd.use { afd ->
                        afd.createInputStream().use { assetIn ->
                            val compressedLen = afd.length
                            val totalForProgress =
                                if (compressedLen == AssetFileDescriptor.UNKNOWN_LENGTH) 0L else compressedLen
                            extractTarBz2(
                                compressedIn = assetIn,
                                compressedTotalBytes = totalForProgress,
                                destRoot = tempExtractRoot,
                                onProgressPercent = onProgressPercent,
                            )
                        }
                    }
                }
                bundledStream != null -> {
                    bundledStream.use { assetIn ->
                        extractTarBz2(
                            compressedIn = assetIn,
                            compressedTotalBytes = 0L,
                            destRoot = tempExtractRoot,
                            onProgressPercent = onProgressPercent,
                        )
                    }
                }
                else -> {
                    FileInputStream(archiveFile).use { fis ->
                        extractTarBz2(
                            compressedIn = fis,
                            compressedTotalBytes = archiveFile.length(),
                            destRoot = tempExtractRoot,
                            onProgressPercent = onProgressPercent,
                        )
                    }
                    archiveFile.delete()
                }
            }
            val extractedModelDir = tempExtractRoot.resolve(MODEL_DIR_NAME)
            if (!isModelDirectoryComplete(extractedModelDir)) {
                return@withContext Result.failure(
                    IllegalStateException("Model files missing after extract"),
                )
            }
            if (destDir.exists()) {
                destDir.deleteRecursively()
            }
            val moved = extractedModelDir.renameTo(destDir)
            if (!moved) {
                extractedModelDir.copyRecursively(destDir, overwrite = true)
            }
            tempExtractRoot.deleteRecursively()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { if (archiveFile.exists()) archiveFile.delete() }
            runCatching { if (tempExtractRoot.exists()) tempExtractRoot.deleteRecursively() }
        }
    }

    private fun isModelDirectoryComplete(dir: File): Boolean {
        if (!dir.isDirectory) return false
        return requiredModelFiles.all { file ->
            val f = File(dir, file.name)
            f.isFile && f.length() >= file.minBytes
        }
    }

    /**
     * @param compressedTotalBytes length of the bzip2 stream; used only for progress (0–99).
     */
    private fun extractTarBz2(
        compressedIn: InputStream,
        compressedTotalBytes: Long,
        destRoot: File,
        onProgressPercent: (Int) -> Unit,
    ) {
        destRoot.mkdirs()
        val rootCanonical = destRoot.canonicalFile
        val rootPath = rootCanonical.path
        val rootPathWithSlash = if (rootPath.endsWith(File.separator)) {
            rootPath
        } else {
            rootPath + File.separator
        }
        var lastReportedPct = -1
        fun reportProgress(consumedCompressed: Long) {
            if (compressedTotalBytes <= 0L) return
            val pct = ((consumedCompressed * 100L) / compressedTotalBytes).toInt().coerceIn(0, 99)
            if (pct != lastReportedPct) {
                lastReportedPct = pct
                onProgressPercent(pct)
            }
        }
        val counting = CountingInputStream(compressedIn, ::reportProgress)
        BufferedInputStream(counting, IO_BUFFER_SIZE).use { bufferedFis ->
            BZip2CompressorInputStream(bufferedFis).use { bz ->
                // Lenient + UTF-8: GNU/PAX long names and odd metadata must not desync the stream.
                TarArchiveInputStream(
                    bz,
                    /* blockSize */ 512,
                    /* recordSize */ 512,
                    StandardCharsets.UTF_8.name(),
                    /* lenient */ true,
                ).use { tar ->
                    var entry = tar.nextTarEntry
                    while (entry != null) {
                        var name = entry.name.trimStart('/')
                        while (name.startsWith("./")) {
                            name = name.removePrefix("./")
                        }
                        val outFile = File(destRoot, name).canonicalFile
                        if (outFile.path != rootPath && !outFile.path.startsWith(rootPathWithSlash)) {
                            throw SecurityException("Illegal tar entry path: $name")
                        }
                        when {
                            entry.isSymbolicLink || entry.isLink -> {
                                // Must consume the entry payload or the entire tar stream becomes misaligned
                                // (symptom: corrupt ONNX -> JNI crash right after "extract").
                                tar.drainEntryBytes(entry)
                            }
                            entry.isDirectory -> {
                                outFile.mkdirs()
                                if (entry.size > 0) {
                                    tar.drainEntryBytes(entry)
                                }
                            }
                            entry.isFile -> {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    val size = entry.size
                                    if (size > 0) {
                                        var remaining = size
                                        val buf = ByteArray(IO_BUFFER_SIZE)
                                        while (remaining > 0) {
                                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                            val r = tar.read(buf, 0, toRead)
                                            if (r <= 0) {
                                                throw IllegalStateException(
                                                    "Unexpected EOF in tar entry ${entry.name}",
                                                )
                                            }
                                            fos.write(buf, 0, r)
                                            remaining -= r
                                        }
                                    }
                                }
                            }
                            else -> {
                                // Block/char device, FIFO, etc.: never write, but always drain.
                                tar.drainEntryBytes(entry)
                            }
                        }
                        entry = tar.nextTarEntry
                    }
                }
            }
        }
        if (compressedTotalBytes > 0L && lastReportedPct < 99) {
            lastReportedPct = 99
            onProgressPercent(99)
        }
    }

    private class CountingInputStream(
        private val upstream: InputStream,
        private val onConsumed: (Long) -> Unit,
    ) : InputStream() {
        private var consumed = 0L

        override fun read(): Int {
            val b = upstream.read()
            if (b >= 0) {
                consumed++
                onConsumed(consumed)
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = upstream.read(b, off, len)
            if (n > 0) {
                consumed += n
                onConsumed(consumed)
            }
            return n
        }

        override fun skip(n: Long): Long {
            val s = upstream.skip(n)
            if (s > 0) {
                consumed += s
                onConsumed(consumed)
            }
            return s
        }

        override fun available(): Int = upstream.available()

        override fun close() {
            upstream.close()
        }
    }

    /**
     * Discards [TarArchiveEntry.size] bytes for the current entry so the next header is read from the
     * correct tar record boundary.
     */
    private fun TarArchiveInputStream.drainEntryBytes(entry: TarArchiveEntry) {
        var remaining = entry.size
        if (remaining <= 0) return
        val buf = ByteArray(IO_BUFFER_SIZE)
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val r = read(buf, 0, toRead)
            if (r <= 0) {
                throw IllegalStateException("Unexpected EOF draining tar entry ${entry.name}")
            }
            remaining -= r
        }
    }
}
