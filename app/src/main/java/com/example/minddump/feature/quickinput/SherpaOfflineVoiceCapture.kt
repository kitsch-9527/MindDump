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

    private var recognizer: OfflineRecognizer? = null
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private val isRecording = AtomicBoolean(false)

    fun isModelInstalled(): Boolean = SherpaOnnxModelInstaller.isModelInstalled(appContext)

    suspend fun ensureEngineLoaded(): Boolean =
        withContext(Dispatchers.Default) {
            if (recognizer != null) return@withContext true
            if (!isModelInstalled()) return@withContext false
            runCatching {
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
            }.onSuccess { rec ->
                recognizer = rec
            }
            recognizer != null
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
    ): Boolean = startRecordingInternal(
        continuous = false,
        pcmOutputFile = null,
        onPartialText = onPartialText,
        onFinalText = onFinalText,
        onError = onError,
    )

    /**
     * Hold-to-talk: runs until [stopRecording]; [onPartialText] receives periodic full-buffer transcripts.
     * Optional [pcmOutputFile] receives raw PCM16 LE mono at 16 kHz.
     */
    fun startContinuousRecording(
        pcmOutputFile: File?,
        onPartialText: (String) -> Unit,
        onError: () -> Unit,
    ): Boolean = startRecordingInternal(
        continuous = true,
        pcmOutputFile = pcmOutputFile,
        onPartialText = onPartialText,
        onFinalText = { },
        onError = onError,
    )

    private fun startRecordingInternal(
        continuous: Boolean,
        pcmOutputFile: File?,
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onError: () -> Unit,
    ): Boolean {
        if (isRecording.get()) return false
        val rec = recognizer ?: return false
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
            try {
                val bufferSize = (0.1 * sampleRate).toInt()
                val buffer = ShortArray(bufferSize)
                while (isRecording.get()) {
                    val n = ar.read(buffer, 0, buffer.size)
                    if (n <= 0) continue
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
                        if (accLen >= MIN_SAMPLES_FOR_LIVE_DECODE &&
                            now - lastLiveDecodeUptimeMs >= LIVE_DECODE_INTERVAL_MS
                        ) {
                            lastLiveDecodeUptimeMs = now
                            val text = decodeSamples(rec, acc, accLen, sampleRate)
                            mainHandler.post { onPartialText(text) }
                        }
                    }
                }
                val finalText = decodeSamples(rec, acc, accLen, sampleRate)
                if (continuous) {
                    mainHandler.post { onPartialText(finalText) }
                } else {
                    mainHandler.post { onFinalText(finalText) }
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

    companion object {
        private const val LIVE_DECODE_INTERVAL_MS = 450L
        private const val MIN_SAMPLES_FOR_LIVE_DECODE = 8000
    }
}
