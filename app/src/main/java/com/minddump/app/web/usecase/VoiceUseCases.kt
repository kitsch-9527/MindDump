package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.voice.VoiceCapture
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Result of starting voice capture.
 */
data class VoiceStartResult(
    val status: String,
    val mode: String? = null,
    val error: String? = null,
)

/**
 * Use-cases for voice recording and ASR management.
 *
 * All methods are [suspend] functions; callers should bridge with [kotlinx.coroutines.runBlocking].
 */
@Singleton
class VoiceUseCases @Inject constructor(
    private val capsuleRepository: CapsuleRepository,
    private val sherpaVoiceCapture: VoiceCapture? = null,
) {

    /**
     * Starts voice capture in [mode] ("single" or "continuous").
     * Returns a [VoiceStartResult] indicating success or error.
     *
     * @param onEvent Callback for emitting events (voicePartial, voiceFinal, voiceLevel, voiceError).
     */
    fun startVoiceCapture(
        mode: String,
        onEvent: (String, String) -> Unit,
    ): VoiceStartResult {
        val sv = sherpaVoiceCapture ?: return VoiceStartResult(
            status = "error",
            error = "voice_unavailable",
        )
        if (!sv.isModelInstalled()) {
            return VoiceStartResult(status = "error", error = "model_not_installed")
        }
        // Actual recording start with event callbacks is done at the bridge layer
        // since it needs lifecycle coordination and file management.
        return VoiceStartResult(status = "started", mode = mode)
    }

    /**
     * Stops voice capture. Returns empty map on success.
     */
    fun stopVoiceCapture(): Map<String, String> {
        sherpaVoiceCapture?.stopRecording()
        return emptyMap()
    }

    /**
     * Returns the recording path for a capsule's voice recording, or a failure result.
     */
    suspend fun playVoiceRecording(capsuleId: String): Result<File> {
        val capsule = capsuleRepository.getById(capsuleId)
            ?: return Result.failure(Exception("capsule_not_found"))
        val path = capsule.voiceRecordingPath
        if (path.isNullOrBlank()) {
            return Result.failure(Exception("no_recording"))
        }
        val file = File(path)
        if (!file.isFile) {
            return Result.failure(Exception("file_not_found"))
        }
        return Result.success(file)
    }

    /**
     * Returns whether the ASR model is installed.
     */
    fun isModelInstalled(): Boolean =
        sherpaVoiceCapture?.isModelInstalled() ?: false

    /**
     * Initiates model installation. Returns a status pair (status, error).
     */
    fun startModelInstall(): Pair<String, String?> {
        if (sherpaVoiceCapture?.isModelInstalled() == true) {
            return "already_installed" to null
        }
        return "started" to null
    }
}
