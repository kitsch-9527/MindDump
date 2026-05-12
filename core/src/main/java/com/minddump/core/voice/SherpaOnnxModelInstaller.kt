package com.minddump.core.voice

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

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
    }

    /** Returns true if the model is already installed. */
    fun isInstalled(): Boolean = SherpaVoiceModelHelper.isModelInstalled(appContext)

    /**
     * Checks whether the bundled model archive exists in APK assets.
     */
    fun hasBundledModel(): Boolean =
        runCatching { appContext.assets.open(ASSET_PATH).use { true } }.getOrDefault(false)

    /**
     * Extracts the bundled model from APK assets to the filesystem.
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

        // First pass: count non-directory entries for progress estimation
        var totalEntries = 0
        appContext.assets.open(ASSET_PATH).use { assetStream ->
            BufferedInputStream(assetStream).use { bis ->
                BZip2CompressorInputStream(bis).use { bz2 ->
                    TarArchiveInputStream(bz2).use { tar ->
                        var e: TarArchiveEntry? = tar.nextEntry
                        while (e != null) {
                            if (!e.isDirectory) totalEntries++
                            e = tar.nextEntry
                        }
                    }
                }
            }
        }

        // Second pass: actual extraction
        val entryTotal = totalEntries.coerceAtLeast(1)
        var processedEntries = 0
        appContext.assets.open(ASSET_PATH).use { assetStream ->
            BufferedInputStream(assetStream).use { bis ->
                BZip2CompressorInputStream(bis).use { bz2 ->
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
                                processedEntries++
                                if (processedEntries % 3 == 0) {
                                    onProgress((processedEntries.toFloat() / entryTotal).coerceIn(0f, 0.95f))
                                }
                            }
                            entry = tar.nextEntry
                        }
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
