package com.minddump.core.voice

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Installs the Sherpa-ONNX SenseVoice model from the APK's bundled asset.
 *
 * The model asset is a tar.bz2 archive located at:
 *   `assets/models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2`
 *
 * Extraction target:
 *   `context.filesDir/sherpa_onnx_models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17/`
 */
class SherpaOnnxModelInstaller(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val modelDir = SherpaVoiceModelHelper.modelDirectory(appContext)

    companion object {
        private const val ASSET_PATH =
            "models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2"
        private const val IO_BUFFER_SIZE = 64 * 1024
        /** Report progress every N bytes of compressed input consumed. */
        private const val PROGRESS_CHUNK_BYTES = 1024 * 1024 // 1 MB
    }

    /** Returns true if the model is already installed. */
    fun isInstalled(): Boolean = SherpaVoiceModelHelper.isModelInstalled(appContext)

    /**
     * Checks whether the bundled model archive exists in APK assets.
     */
    fun hasBundledModel(): Boolean =
        runCatching { appContext.assets.open(ASSET_PATH).use { true } }.getOrDefault(false)

    /**
     * Extracts the bundled model from APK assets to the filesystem using a single pass.
     * Progress is based on compressed bytes consumed, so the bar moves smoothly
     * from the start without an initial stall.
     *
     * This method is synchronous and should be called on a background thread.
     *
     * @param onProgress Called with progress [0.0..1.0] during extraction.
     * @return Result.success if installed; Result.failure otherwise.
     */
    fun installBlocking(onProgress: (Float) -> Unit = {}): Result<Unit> = runCatching {
        if (isInstalled()) {
            onProgress(1f)
            return@runCatching
        }
        onProgress(0f)

        val stageDir = File(appContext.filesDir, "sherpa_onnx_models/.install_staging")
        stageDir.mkdirs()

        // Get total compressed size for byte-based progress
        val totalBytes = appContext.assets.openFd(ASSET_PATH).length
        var compressedBytesRead = 0L
        var nextProgressThreshold = 1024L * 256L // first report at 256KB

        appContext.assets.open(ASSET_PATH).use { assetStream ->
            val countingStream = object : FilterInputStream(BufferedInputStream(assetStream)) {
                override fun read(): Int {
                    val b = super.read()
                    if (b >= 0) {
                        compressedBytesRead++
                        if (compressedBytesRead >= nextProgressThreshold) {
                            nextProgressThreshold = compressedBytesRead + PROGRESS_CHUNK_BYTES
                            val p = (compressedBytesRead.toFloat() / totalBytes).coerceIn(0f, 0.95f)
                            onProgress(p)
                        }
                    }
                    return b
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, len)
                    if (n > 0) {
                        compressedBytesRead += n
                        if (compressedBytesRead >= nextProgressThreshold) {
                            nextProgressThreshold = compressedBytesRead + PROGRESS_CHUNK_BYTES
                            val p = (compressedBytesRead.toFloat() / totalBytes).coerceIn(0f, 0.95f)
                            onProgress(p)
                        }
                    }
                    return n
                }
            }
            BZip2CompressorInputStream(countingStream).use { bz2 ->
                TarArchiveInputStream(bz2).use { tar ->
                    var entry: TarArchiveEntry? = tar.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val relativeName = stripTopLevelDir(entry.name)
                            if (relativeName != null) {
                                val outFile = File(stageDir, relativeName)
                                outFile.parentFile?.mkdirs()
                                extractEntry(tar, entry, outFile)
                            }
                        }
                        entry = tar.nextEntry
                    }
                }
            }
        }

        // Move files from staging to target
        val stagedFiles = stageDir.listFiles()
        if (stagedFiles != null) {
            for (f in stagedFiles) {
                val target = File(modelDir, f.name)
                if (f.isDirectory) {
                    f.copyRecursively(target, overwrite = true)
                    f.deleteRecursively()
                } else {
                    f.copyTo(target, overwrite = true)
                    f.delete()
                }
            }
        }
        stageDir.delete()

        if (!isInstalled()) {
            throw IOException("Model extraction completed but verification failed: files missing or incomplete")
        }

        onProgress(1f)
    }

    /** Strips the top-level directory name from a tarball entry path. */
    private fun stripTopLevelDir(path: String): String? {
        val idx = path.indexOf('/')
        return if (idx >= 0 && idx + 1 < path.length) path.substring(idx + 1) else null
    }

    /** Extracts a single tar entry, reading exactly [entry.size] bytes. */
    private fun extractEntry(tar: TarArchiveInputStream, entry: TarArchiveEntry, dest: File) {
        FileOutputStream(dest).use { fos ->
            val size = entry.size
            if (size > 0) {
                var remaining = size
                val buf = ByteArray(IO_BUFFER_SIZE)
                while (remaining > 0) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val r = tar.read(buf, 0, toRead)
                    if (r <= 0) throw IOException("Unexpected EOF in tar entry ${entry.name}")
                    fos.write(buf, 0, r)
                    remaining -= r
                }
            }
        }
    }
}
