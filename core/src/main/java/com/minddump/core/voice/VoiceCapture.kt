package com.minddump.core.voice

import java.io.File
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction for voice capture with ASR (automatic speech recognition).
 *
 * Implementations provide microphone recording, real-time audio level feedback,
 * and built-in speech-to-text via onPartialText/onFinalText callbacks.
 */
interface VoiceCapture {

    /** Normalized audio level in [0, 1], emitted at ~25 Hz while recording. */
    val audioLevel: StateFlow<Float>

    /** True while the microphone is actively recording. */
    val isRecording: StateFlow<Boolean>

    /** Returns true if the ASR model files are present on disk. */
    fun isModelInstalled(): Boolean

    /**
     * Loads the ASR engine (typically on [kotlinx.coroutines.Dispatchers.Default]).
     * Returns true on success.
     */
    suspend fun ensureEngineLoaded(): Boolean

    /**
     * 卸载 ASR 引擎以释放常驻内存（大模型会话可达数百 MB）。录音进行中应拒绝并返回 false；
     * 卸载后 [ensureEngineLoaded] 可重新加载，实例继续可用。不支持卸载的实现返回 false。
     */
    fun unloadEngine(): Boolean = false

    /**
     * Single-utterance recording: runs until [stopRecording] is called.
     *
     * @param onPartialText Receives intermediate transcript text.
     * @param onFinalText Receives the final decoded text after [stopRecording].
     * @param onError Called on audio or decode failure.
     * @param onInputLevel Normalized loudness in [0, 1], throttled to ~25 Hz on the main thread.
     * @param onInputPcmSamples Downsampled waveform preview in [-1, 1], same throttle.
     * @param pcmPreviewSamples Number of waveform preview points (clamped to 16..256).
     * @param pcmOutputFile When non-null, raw PCM16 LE mono at 16 kHz is appended for offline WAV conversion.
     * @return true if recording started, false if already recording or mic unavailable.
     */
    fun startRecording(
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: () -> Unit,
        onInputLevel: ((Float) -> Unit)? = null,
        onInputPcmSamples: ((FloatArray) -> Unit)? = null,
        pcmPreviewSamples: Int = 48,
        pcmOutputFile: File? = null,
    ): Boolean

    /**
     * Continuous (hold-to-talk) recording: runs until [stopRecording] is called.
     * [onPartialText] receives periodic **full-snapshot** transcripts (confirmed prefix +
     * current tail window; replace semantics — consumers overwrite the whole display).
     * On stop the authoritative final transcript is delivered via [onFinalText], and is
     * also mirrored once to [onPartialText] with identical text (legacy consumers dedupe
     * naturally; the frozen `voicePartial`/`voiceFinal` wire contract lives at the bridge layer).
     *
     * @param pcmOutputFile When non-null, raw PCM16 LE mono at 16 kHz is appended.
     * @param onPartialText Receives periodic full-snapshot transcripts during recording.
     * @param onError Called on audio or decode failure.
     * @param onInputLevel Normalized loudness in [0, 1], throttled to ~25 Hz.
     * @param onInputPcmSamples Downsampled waveform preview in [-1, 1], same throttle.
     * @param pcmPreviewSamples Number of waveform preview points (clamped to 16..256).
     * @param allowStartBeforeEngineReady When true, starts AudioRecord and PCM capture immediately
     *   while [ensureEngineLoaded] runs in parallel; recognition begins once the engine is ready.
     * @param onFinalText Receives the authoritative final transcript after [stopRecording].
     *   Trailing default keeps existing named-argument callers source compatible.
     * @return true if recording started.
     */
    fun startContinuousRecording(
        pcmOutputFile: File? = null,
        onPartialText: (String) -> Unit,
        onError: () -> Unit,
        onInputLevel: ((Float) -> Unit)? = null,
        onInputPcmSamples: ((FloatArray) -> Unit)? = null,
        pcmPreviewSamples: Int = 48,
        allowStartBeforeEngineReady: Boolean = false,
        onFinalText: (String) -> Unit = {},
    ): Boolean

    /** Stops the microphone and joins the worker thread. Safe to call when idle. */
    fun stopRecording()

    /** Releases resources (recognizer, etc.). Do not use the instance after this call. */
    fun release()
}
