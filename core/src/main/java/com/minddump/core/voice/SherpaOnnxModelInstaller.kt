package com.minddump.core.voice

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

// ============================================================================
// Sherpa-ONNX Model Installer
// ============================================================================
// Handles detection, extraction from APK assets, and fallback detection for
// the SenseVoice ONNX model used by SherpaOfflineVoiceCapture.
//
// The model is bundled as:
//   assets/models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2
//
// When extracted, the tarball produces a top-level directory of the same name,
// so this installer creates a temporary staging directory and moves files into
// the model directory (sherpa_onnx_models/<model-dir>/).
// ============================================================================

/**
 * Installs the Sherpa-ONNX SenseVoice model from the APK's bundled asset.
 *
 * The model asset is a tar.bz2 archive located at:
 *   `assets/models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2`
 *
 * Extraction target:
 *   `context.filesDir/sherpa_onnx_models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17/`
 *
 * @property context Android context (application context is used internally).
 */
class SherpaOnnxModelInstaller(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val modelDir = SherpaVoiceModelHelper.modelDirectory(appContext)

    companion object {
        private const val ASSET_PATH =
            "models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2"
        private const val TAG = "SherpaOnnxModelInst"
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /** Returns true if the model is already installed. */
    fun isInstalled(): Boolean = SherpaVoiceModelHelper.isModelInstalled(appContext)

    /**
     * Extracts the bundled model from APK assets to the filesystem.
     *
     * This method is synchronous and should be called on a background thread.
     *
     * @param onProgress Called with progress [0.0..1.0] during extraction.
     * @return Result.success if installed or already installed; Result.failure otherwise.
     */
    fun installBlocking(onProgress: (Float) -> Unit = {}): Result<Unit> = runCatching {
        if (isInstalled()) {
            onProgress(1f)
            return@runCatching
        }

        modelDir.mkdirs()
        val stageDir = File(appContext.filesDir, "sherpa_onnx_models/.install_staging")
        stageDir.mkdirs()

        // Open the bundled tar.bz2 asset and extract to staging
        onProgress(0f)
        appContext.assets.open(ASSET_PATH).use { assetStream ->
            BufferedInputStream(assetStream).use { bis ->
                BZip2CompressorInputStream(bis).use { bz2 ->
                    TarArchiveInputStream(bz2).use { tar ->
                        var entry: TarArchiveEntry? = tar.nextEntry
                        var entryCount = 0
                        // Count total entries first for progress estimation
                        val total = countTarEntries(tar)
                        tar.close()
                        // Re-open for actual extraction
                        appContext.assets.open(ASSET_PATH).use { retry ->
                            BufferedInputStream(retry).use { bis2 ->
                                BZip2CompressorInputStream(bis2).use { bz2_2 ->
                                    TarArchiveInputStream(bz2_2).use { tar2 ->
                                        var e: TarArchiveEntry? = tar2.nextEntry
                                        while (e != null) {
                                            if (!e.isDirectory) {
                                                val relativeName = stripTopLevelDir(e.name)
                                                if (relativeName != null) {
                                                    val outFile = File(stageDir, relativeName)
                                                    outFile.parentFile?.mkdirs()
                                                    FileOutputStream(outFile).use { fos ->
                                                        tar2.transferTo(fos)
                                                    }
                                                }
                                            }
                                            entryCount++
                                            if (total > 0 && entryCount % 5 == 0) {
                                                onProgress((entryCount.toFloat() / total).coerceIn(0f, 0.95f))
                                            }
                                            e = tar2.nextEntry
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Move files from staging to target model directory
        val stagedFiles = stageDir.listFiles()
        if (stagedFiles != null) {
            for (f in stagedFiles) {
                val target = File(modelDir, f.name)
                if (f.isDirectory) {
                    f.copyRecursively(target, overwrite = true)
                } else {
                    f.copyTo(target, overwrite = true)
                }
                f.delete()
            }
        }
        stageDir.delete()

        if (!isInstalled()) {
            throw IOException("Model extraction completed but verification failed: missing required files")
        }

        onProgress(1f)
    }

    // ------------------------------------------------------------------
    // Internal helpers
    // ------------------------------------------------------------------

    /**
     * Strips the top-level directory name from a tarball entry path.
     * e.g. "sherpa-onnx-sense-voice-.../tokens.txt" -> "tokens.txt"
     */
    private fun stripTopLevelDir(path: String): String? {
        val idx = path.indexOf('/')
        return if (idx >= 0 && idx + 1 < path.length) path.substring(idx + 1) else null
    }

    /**
     * Counts the number of entries (non-directory files) in a tar archive.
     * Resets the stream position by re-opening the asset.
     */
    private fun countTarEntries(tar: TarArchiveInputStream): Int {
        var count = 0
        var e: TarArchiveEntry? = tar.nextEntry
        while (e != null) {
            count++
            e = tar.nextEntry
        }
        return count
    }
}
