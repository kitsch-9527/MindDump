package com.minddump.core.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.HomophoneReplacerConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

// ============================================================================
// Sherpa-ONNX Voice Capture
// ============================================================================

/**
 * Local ASR using Sherpa-ONNX **offline** SenseVoice with inverse text normalization (ITN) enabled
 * so Chinese results include punctuation (see upstream SenseVoice docs).
 * Live preview re-decodes the full buffered waveform periodically while the mic is open.
 *
 * @property context Android context (application context is used internally).
 */
class SherpaOfflineVoiceCapture(
    context: Context,
) : VoiceCapture {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: OfflineRecognizer? = null
    private val recognizerInitLock = Any()

    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private val recordingFlag = AtomicBoolean(false)

    /** @see VoiceCapture.audioLevel */
    private val _audioLevel = MutableStateFlow(0f)
    override val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    /** @see VoiceCapture.isRecording */
    private val _isRecording = MutableStateFlow(false)
    override val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /** Returns true if the SenseVoice model files are present on disk. */
    override fun isModelInstalled(): Boolean = SherpaVoiceModelHelper.isModelInstalled(appContext)

    /**
     * Loads the Sherpa-ONNX engine on [Dispatchers.Default]. Returns true on success.
     */
    override suspend fun ensureEngineLoaded(): Boolean =
        withContext(Dispatchers.Default) {
            synchronized(recognizerInitLock) {
                if (recognizer != null) return@withContext true
            }
            if (!isModelInstalled()) return@withContext false

            val modelDir = SherpaVoiceModelHelper.modelDirectory(appContext)
            val files = SherpaVoiceModelHelper.resolveAsrModelFiles(modelDir) ?: return@withContext false
            val senseVoiceConfig = OfflineSenseVoiceModelConfig(
                model = files.model.absolutePath,
                language = "auto",
                useInverseTextNormalization = true,
            )
            val modelConfig = OfflineModelConfig(
                senseVoice = senseVoiceConfig,
                tokens = files.tokens.absolutePath,
                numThreads = 2,
                debug = false,
                provider = "cpu",
                modelType = "",
            )
            val featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80, dither = 0f)
            val config = OfflineRecognizerConfig(
                featConfig = featConfig,
                modelConfig = modelConfig,
                hr = HomophoneReplacerConfig(),
                decodingMethod = "greedy_search",
                maxActivePaths = 4,
                hotwordsFile = "",
                hotwordsScore = 1.5f,
                ruleFsts = "",
                ruleFars = "",
                blankPenalty = 0.0f,
            )
            val rec = OfflineRecognizer(assetManager = null, config = config)
            synchronized(recognizerInitLock) { recognizer = rec }
            true
        }

    /**
     * Stops the microphone and joins the worker thread. Safe to call when idle.
     */
    override fun stopRecording() {
        recordingFlag.set(false)
        _isRecording.value = false
        try {
            recordThread?.join(2500)
        } catch (_: InterruptedException) {
        }
        recordThread = null
        audioRecord?.run {
            try {
                stop()
            } catch (_: Exception) {
            }
            release()
        }
        audioRecord = null
    }

    /**
     * Releases the recognizer and stops recording. The instance must not be used after this call.
     */
    override fun release() {
        recordingFlag.set(false)
        _isRecording.value = false
        stopRecording()
        recognizer?.release()
        recognizer = null
    }

    /**
     * Single utterance: runs until [stopRecording]; final text is produced from a full-buffer decode.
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
    override fun startRecording(
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: () -> Unit,
        onInputLevel: ((Float) -> Unit)?,
        onInputPcmSamples: ((FloatArray) -> Unit)?,
        pcmPreviewSamples: Int,
        pcmOutputFile: File?,
    ): Boolean = startRecordingInternal(
        continuous = false,
        allowStartBeforeEngineReady = false,
        pcmOutputFile = pcmOutputFile,
        onPartialText = onPartialText,
        onFinalText = onFinalText,
        onError = onError,
        onInputLevel = onInputLevel,
        onInputPcmSamples = onInputPcmSamples,
        pcmPreviewSamples = pcmPreviewSamples,
    )

    /**
     * Hold-to-talk: runs until [stopRecording]; [onPartialText] receives periodic full-buffer transcripts.
     *
     * @param pcmOutputFile When non-null, raw PCM16 LE mono at 16 kHz is appended.
     * @param onPartialText Receives periodic transcripts during recording.
     * @param onError Called on audio or decode failure.
     * @param onInputLevel Normalized loudness in [0, 1], throttled to ~25 Hz.
     * @param onInputPcmSamples Downsampled waveform preview in [-1, 1], same throttle.
     * @param pcmPreviewSamples Number of waveform preview points (clamped to 16..256).
     * @param allowStartBeforeEngineReady When true, starts [AudioRecord] and PCM capture immediately
     *   while [ensureEngineLoaded] runs in parallel; recognition begins once the engine is ready.
     * @return true if recording started.
     */
    override fun startContinuousRecording(
        pcmOutputFile: File?,
        onPartialText: (String) -> Unit,
        onError: () -> Unit,
        onInputLevel: ((Float) -> Unit)?,
        onInputPcmSamples: ((FloatArray) -> Unit)?,
        pcmPreviewSamples: Int,
        allowStartBeforeEngineReady: Boolean,
    ): Boolean = startRecordingInternal(
        continuous = true,
        allowStartBeforeEngineReady = allowStartBeforeEngineReady,
        pcmOutputFile = pcmOutputFile,
        onPartialText = onPartialText,
        onFinalText = { },
        onError = onError,
        onInputLevel = onInputLevel,
        onInputPcmSamples = onInputPcmSamples,
        pcmPreviewSamples = pcmPreviewSamples,
    )

    // ------------------------------------------------------------------
    // Internal implementation
    // ------------------------------------------------------------------

    private fun startRecordingInternal(
        continuous: Boolean,
        allowStartBeforeEngineReady: Boolean = false,
        pcmOutputFile: File?,
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: () -> Unit,
        onInputLevel: ((Float) -> Unit)?,
        onInputPcmSamples: ((FloatArray) -> Unit)?,
        pcmPreviewSamples: Int,
    ): Boolean {
        if (recordingFlag.get()) return false
        val deferredEngine = continuous && allowStartBeforeEngineReady
        if (!deferredEngine && recognizer == null) return false
        val sampleRate = 16_000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBytes <= 0) return false
        val ar = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            channelConfig,
            audioFormat,
            minBytes * 2,
        )
        if (ar.state != AudioRecord.STATE_INITIALIZED) {
            ar.release()
            return false
        }
        if (!recordingFlag.compareAndSet(false, true)) {
            ar.release()
            return false
        }
        _isRecording.value = true
        audioRecord = ar
        ar.startRecording()
        val pcmOut = pcmOutputFile?.let { BufferedOutputStream(FileOutputStream(it)) }

        val recNonDeferred = if (!deferredEngine) recognizer else null

        recordThread = Thread({
            var acc = FloatArray(sampleRate * 5)
            var accLen = 0
            var lastLiveDecodeUptimeMs = 0L
            var lastLevelPostMs = 0L
            var maxLevelSincePost = 0f
            val pcmCb = onInputPcmSamples
            val previewPoints = pcmPreviewSamples.coerceIn(16, 256)

            try {
                val bufferSize = (0.1 * sampleRate).toInt()
                val buffer = ShortArray(bufferSize)

                while (recordingFlag.get()) {
                    val n = ar.read(buffer, 0, buffer.size)
                    if (n <= 0) continue

                    // ---- Volume level normalization ----
                    val levelCb = onInputLevel
                    if ((levelCb != null || pcmCb != null) && n > 0) {
                        var sum = 0.0
                        var peak = 0f
                        for (i in 0 until n) {
                            val s = buffer[i] / 32768.0
                            sum += s * s
                            val a = kotlin.math.abs(buffer[i].toInt()) / 32768f
                            if (a > peak) peak = a
                        }
                        val rms = kotlin.math.sqrt(sum / n).toFloat()
                        val fromRms = (rms * 28f).toDouble().pow(0.62).toFloat().coerceIn(0f, 1f)
                        val fromPeak = (peak * 3.2f).coerceIn(0f, 1f)
                        val normalized = kotlin.math.max(fromRms, fromPeak).coerceIn(0f, 1f)
                        if (normalized > maxLevelSincePost) maxLevelSincePost = normalized
                        val now = SystemClock.uptimeMillis()
                        if (now - lastLevelPostMs >= LEVEL_UI_INTERVAL_MS) {
                            lastLevelPostMs = now
                            val outLevel = maxLevelSincePost
                            maxLevelSincePost = 0f
                            val pcmPreview = if (pcmCb != null) {
                                pcmPreviewSamples(buffer, n, previewPoints)
                            } else null
                            val outPcmCb = pcmCb
                            _audioLevel.value = outLevel
                            mainHandler.post {
                                levelCb?.invoke(outLevel)
                                if (pcmPreview != null && outPcmCb != null) outPcmCb(pcmPreview)
                            }
                        }
                    }

                    // ---- Raw PCM file output ----
                    pcmOut?.run {
                        for (i in 0 until n) {
                            val v = buffer[i].toInt()
                            write(v and 0xFF)
                            write((v shr 8) and 0xFF)
                        }
                        flush()
                    }

                    // ---- Audio accumulation ----
                    if (accLen + n > acc.size) {
                        acc = acc.copyOf((accLen + n) * 2)
                    }
                    var w = accLen
                    for (i in 0 until n) {
                        acc[w++] = buffer[i] / 32768.0f
                    }
                    accLen = w

                    // ---- Live decode loop ----
                    if (continuous) {
                        val now = SystemClock.uptimeMillis()
                        val recLive = if (deferredEngine) recognizer else recNonDeferred
                        if (recLive != null &&
                            accLen >= MIN_SAMPLES_FOR_LIVE_DECODE &&
                            now - lastLiveDecodeUptimeMs >= LIVE_DECODE_INTERVAL_MS
                        ) {
                            lastLiveDecodeUptimeMs = now
                            val text = decodeSamples(recLive, acc, accLen, sampleRate)
                            mainHandler.post { onPartialText(text) }
                        }
                    }
                }

                // ---- Final decode ----
                val recFinal = if (deferredEngine) waitForRecognizerAfterStop(accLen) else recNonDeferred
                when {
                    recFinal != null -> {
                        val finalText = decodeSamples(recFinal, acc, accLen, sampleRate)
                        if (continuous) {
                            mainHandler.post { onPartialText(finalText) }
                        } else {
                            mainHandler.post { onFinalText(finalText) }
                        }
                    }
                    continuous && deferredEngine && accLen >= MIN_SAMPLES_FINAL_WITHOUT_ENGINE -> {
                        mainHandler.post { onError() }
                    }
                }
            } catch (_: Exception) {
                mainHandler.post { onError() }
            } finally {
                try {
                    pcmOut?.close()
                } catch (_: Exception) {
                }
            }
        }, "minddump-sherpa-asr").also { it.start() }
        return true
    }

    /** After [isRecording] is cleared, blocks briefly so a final decode can run
     * if the engine was still loading. */
    private fun waitForRecognizerAfterStop(accLen: Int): OfflineRecognizer? {
        var r = recognizer
        if (r != null || accLen < MIN_SAMPLES_FINAL_WITHOUT_ENGINE) return r
        val deadline = SystemClock.uptimeMillis() + ENGINE_WAIT_AFTER_STOP_MS
        while (r == null && SystemClock.uptimeMillis() < deadline) {
            try {
                Thread.sleep(ENGINE_WAIT_POLL_MS)
            } catch (_: InterruptedException) { break }
            r = recognizer
        }
        return r
    }

    private fun decodeSamples(
        rec: OfflineRecognizer,
        samples: FloatArray,
        sampleCount: Int,
        sampleRate: Int,
    ): String {
        if (sampleCount <= 0) return ""
        val chunk = samples.copyOf(sampleCount)
        val stream = rec.createStream()
        return try {
            stream.acceptWaveform(chunk, sampleRate)
            rec.decode(stream)
            rec.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    /**
     * Down-samples a [ShortArray] to a given number of [FloatArray] points in [-1, 1],
     * using min/max peak detection per bucket.
     */
    private fun pcmPreviewSamples(buffer: ShortArray, count: Int, outPoints: Int): FloatArray {
        if (count <= 0 || outPoints <= 0) return FloatArray(0)
        val out = FloatArray(outPoints)
        if (count == 1) {
            val v = (buffer[0].toFloat() / 32768f).coerceIn(-1f, 1f)
            for (i in out.indices) out[i] = v
            return out
        }
        val denom = outPoints.coerceAtLeast(1)
        for (i in 0 until outPoints) {
            val start = (i * count / denom).coerceIn(0, count - 1)
            val endExclusive = (((i + 1) * count / denom).coerceAtLeast(start + 1)).coerceAtMost(count)
            var minV = Short.MAX_VALUE.toInt()
            var maxV = Short.MIN_VALUE.toInt()
            var j = start
            while (j < endExclusive) {
                val s = buffer[j].toInt()
                if (s < minV) minV = s
                if (s > maxV) maxV = s
                j++
            }
            val chosen = if (kotlin.math.abs(maxV) >= kotlin.math.abs(minV)) maxV else minV
            out[i] = (chosen.toFloat() / 32768f).coerceIn(-1f, 1f)
        }
        return out
    }

    companion object {
        private const val LIVE_DECODE_INTERVAL_MS = 450L
        private const val MIN_SAMPLES_FOR_LIVE_DECODE = 8000
        /** ~100ms at 16 kHz; align with discard threshold elsewhere for very short noise. */
        private const val MIN_SAMPLES_FINAL_WITHOUT_ENGINE = 1600
        internal const val ENGINE_WAIT_AFTER_STOP_MS = 20_000L
        internal const val ENGINE_WAIT_POLL_MS = 30L
        private const val LEVEL_UI_INTERVAL_MS = 40L
        private const val PCM_PREVIEW_SAMPLES_DEFAULT = 48
    }
}

/**
 * Internal helper for Sherpa-ONNX model directory resolution.
 *
 * Expects the SenseVoice model to be extracted under
 * ``context.filesDir/sherpa_onnx_models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17/``.
 */
internal object SherpaVoiceModelHelper {

    private const val MODEL_DIR_NAME =
        "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17"

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "sherpa_onnx_models/$MODEL_DIR_NAME")

    fun isModelInstalled(context: Context): Boolean {
        val dir = modelDirectory(context)
        return isModelDirectoryComplete(dir)
    }

    private fun isModelDirectoryComplete(dir: File): Boolean {
        if (!dir.isDirectory) return false
        val tokens = File(dir, "tokens.txt")
        if (!tokens.isFile || tokens.length() < 1024L) return false
        val int8 = File(dir, "model.int8.onnx")
        val fp32 = File(dir, "model.onnx")
        val hasOnnx =
            (int8.isFile && int8.length() >= 20L * 1024 * 1024) ||
                (fp32.isFile && fp32.length() >= 40L * 1024 * 1024)
        return hasOnnx
    }

    fun resolveAsrModelFiles(modelDir: File): SherpaOnnxOfflineAsrModelFiles? {
        val tokens = File(modelDir, "tokens.txt").takeIf { it.isFile && it.length() > 0 } ?: return null
        val int8 = File(modelDir, "model.int8.onnx").takeIf { it.isFile && it.length() > 0 }
        val fp32 = File(modelDir, "model.onnx").takeIf { it.isFile && it.length() > 0 }
        val model = int8 ?: fp32 ?: return null
        return SherpaOnnxOfflineAsrModelFiles(model = model, tokens = tokens)
    }
}

internal data class SherpaOnnxOfflineAsrModelFiles(
    val model: File,
    val tokens: File,
)
