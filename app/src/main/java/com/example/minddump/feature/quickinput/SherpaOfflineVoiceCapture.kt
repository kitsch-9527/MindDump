package com.example.minddump.feature.quickinput

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller
import com.example.minddump.settings.speech.resolveSherpaOnnxOfflineAsrModelFiles
import com.k2fsa.sherpa.onnx.HomophoneReplacerConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.getFeatureConfig
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.jvm.Volatile
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Local ASR using Sherpa-ONNX **offline** SenseVoice with inverse text normalization (ITN) enabled
 * so Chinese results include punctuation (see upstream SenseVoice docs).
 * Live preview re-decodes the full buffered waveform periodically while the mic is open.
 */
class SherpaOfflineVoiceCapture(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var recognizer: OfflineRecognizer? = null
    private val recognizerInitLock = Any()
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private val isRecording = AtomicBoolean(false)

    fun isModelInstalled(): Boolean = SherpaOnnxModelInstaller.isModelInstalled(appContext)

    suspend fun ensureEngineLoaded(): Boolean =
        withContext(Dispatchers.Default) {
            synchronized(recognizerInitLock) {
                if (recognizer != null) return@withContext true
            }
            if (!isModelInstalled()) return@withContext false
            val built = runCatching {
                val modelDir = SherpaOnnxModelInstaller.modelDirectory(appContext)
                val files = resolveSherpaOnnxOfflineAsrModelFiles(modelDir)
                    ?: error("Model files are incomplete.")
                val modelConfig = OfflineModelConfig(
                    senseVoice = OfflineSenseVoiceModelConfig(
                        model = files.model.absolutePath,
                        language = "zh",
                        useInverseTextNormalization = true,
                    ),
                    tokens = files.tokens.absolutePath,
                    numThreads = 2,
                    debug = false,
                    provider = "cpu",
                    modelType = "",
                )
                val config = OfflineRecognizerConfig(
                    featConfig = getFeatureConfig(sampleRate = 16_000, featureDim = 80),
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
                OfflineRecognizer(assetManager = null, config = config)
            }.getOrNull() ?: return@withContext false
            synchronized(recognizerInitLock) {
                if (recognizer == null) {
                    recognizer = built
                } else {
                    built.release()
                }
            }
            true
        }

    /**
     * Stops the microphone and joins the worker thread. Safe to call when idle.
     */
    fun stopRecording() {
        isRecording.set(false)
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

    fun release() {
        stopRecording()
        recognizer?.release()
        recognizer = null
    }

    /**
     * Single utterance: runs until [stopRecording]; final text is produced from a full-buffer decode.
     */
    fun startRecording(
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: () -> Unit,
        /** Normalized approximate loudness in \[0,1\], throttled on the main thread while the mic is open. */
        onInputLevel: ((Float) -> Unit)? = null,
        /** Real signed PCM preview samples in \[-1,1\], throttled like [onInputLevel]. */
        onInputPcmSamples: ((FloatArray) -> Unit)? = null,
        pcmPreviewSamples: Int = PCM_PREVIEW_SAMPLES_DEFAULT,
        /** When non-null, raw PCM16 LE mono at 16 kHz is appended for offline WAV conversion. */
        pcmOutputFile: File? = null,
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
     * Optional [pcmOutputFile] receives raw PCM16 LE mono at 16 kHz.
     */
    fun startContinuousRecording(
        pcmOutputFile: File?,
        onPartialText: (String) -> Unit,
        onError: () -> Unit,
        onInputLevel: ((Float) -> Unit)? = null,
        onInputPcmSamples: ((FloatArray) -> Unit)? = null,
        pcmPreviewSamples: Int = PCM_PREVIEW_SAMPLES_DEFAULT,
        /**
         * When true, starts [AudioRecord] and PCM capture immediately while [ensureEngineLoaded]
         * runs in parallel; recognition begins once the engine is ready (including buffered audio).
         */
        allowStartBeforeEngineReady: Boolean = false,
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
        if (isRecording.get()) return false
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
        if (!isRecording.compareAndSet(false, true)) {
            ar.release()
            return false
        }
        audioRecord = ar
        ar.startRecording()
        val pcmOut = pcmOutputFile?.let { BufferedOutputStream(FileOutputStream(it)) }
        recordThread = Thread({
            var acc = FloatArray(sampleRate * 5)
            var accLen = 0
            var lastLiveDecodeUptimeMs = 0L
            var lastLevelPostMs = 0L
            var maxLevelSincePost = 0f
            val pcmCb = onInputPcmSamples
            val previewPoints = pcmPreviewSamples.coerceIn(16, 256)
            val recNonDeferred = if (!deferredEngine) recognizer else null
            try {
                val bufferSize = (0.1 * sampleRate).toInt()
                val buffer = ShortArray(bufferSize)
                while (isRecording.get()) {
                    val n = ar.read(buffer, 0, buffer.size)
                    if (n <= 0) continue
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
                        // RMS of speech is often ~1e-3…3e-2 in [-1,1]; peak is more visible for UI.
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
                            } else {
                                null
                            }
                            val outPcmCb = pcmCb
                            mainHandler.post {
                                levelCb?.invoke(outLevel)
                                if (pcmPreview != null && outPcmCb != null) outPcmCb(pcmPreview)
                            }
                        }
                    }
                    pcmOut?.run {
                        for (i in 0 until n) {
                            val v = buffer[i].toInt()
                            write(v and 0xFF)
                            write((v shr 8) and 0xFF)
                        }
                        flush()
                    }
                    if (accLen + n > acc.size) {
                        acc = acc.copyOf((accLen + n) * 2)
                    }
                    var w = accLen
                    for (i in 0 until n) {
                        acc[w++] = buffer[i] / 32768.0f
                    }
                    accLen = w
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
                val recFinal = if (deferredEngine) {
                    waitForRecognizerAfterStop(accLen)
                } else {
                    recNonDeferred
                }
                when {
                    recFinal != null -> {
                        val finalText =
                            if (accLen > 0) decodeSamples(recFinal, acc, accLen, sampleRate) else ""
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

    /** After [isRecording] is cleared, blocks briefly so a final decode can run if the engine was still loading. */
    private fun waitForRecognizerAfterStop(accLen: Int): OfflineRecognizer? {
        var r = recognizer
        if (r != null || accLen < MIN_SAMPLES_FINAL_WITHOUT_ENGINE) return r
        val deadline = SystemClock.uptimeMillis() + ENGINE_WAIT_AFTER_STOP_MS
        while (r == null && SystemClock.uptimeMillis() < deadline) {
            try {
                Thread.sleep(ENGINE_WAIT_POLL_MS)
            } catch (_: InterruptedException) {
                break
            }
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
        /** ~100ms at 16kHz; align with discard threshold elsewhere for very short noise. */
        private const val MIN_SAMPLES_FINAL_WITHOUT_ENGINE = 1600
        private const val ENGINE_WAIT_AFTER_STOP_MS = 20_000L
        private const val ENGINE_WAIT_POLL_MS = 30L
        private const val LEVEL_UI_INTERVAL_MS = 40L
        private const val PCM_PREVIEW_SAMPLES_DEFAULT = 48
    }
}
