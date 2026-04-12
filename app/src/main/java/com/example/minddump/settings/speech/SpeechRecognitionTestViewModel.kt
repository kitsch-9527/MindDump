package com.example.minddump.settings.speech

import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.k2fsa.sherpa.onnx.HomophoneReplacerConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.getFeatureConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SherpaTestUiState(
    val phase: SherpaPhase = SherpaPhase.Idle,
    val downloadPercent: Int? = null,
    val liveText: String = "",
    val historyText: String = "",
    val errorMessage: String? = null,
)

enum class SherpaPhase {
    Idle,
    Downloading,
    Extracting,
    InitializingEngine,
    Ready,
    Recording,
    Error,
}

class SpeechRecognitionTestViewModel(application: Application) : AndroidViewModel(application) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _sherpaUi = MutableStateFlow(SherpaTestUiState())
    val sherpaUi: StateFlow<SherpaTestUiState> = _sherpaUi.asStateFlow()

    private var recognizer: OfflineRecognizer? = null
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private val isRecording = AtomicBoolean(false)

    fun refreshSherpaInstallState() {
        ensureRecognizerLoadedIfModelPresent()
    }

    fun downloadSherpaModel() {
        if (_sherpaUi.value.phase == SherpaPhase.Downloading ||
            _sherpaUi.value.phase == SherpaPhase.Extracting ||
            _sherpaUi.value.phase == SherpaPhase.InitializingEngine
        ) {
            return
        }
        if (SherpaOnnxModelInstaller.isModelInstalled(getApplication())) {
            loadRecognizerFromDisk()
            return
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val fromBundled =
                SherpaOnnxModelInstaller.hasBundledModelArchive(app) &&
                    !SherpaOnnxModelInstaller.isModelInstalled(app)
            _sherpaUi.update {
                if (fromBundled) {
                    SherpaTestUiState(
                        phase = SherpaPhase.Extracting,
                        downloadPercent = null,
                        errorMessage = null,
                    )
                } else {
                    SherpaTestUiState(
                        phase = SherpaPhase.Downloading,
                        downloadPercent = 0,
                        errorMessage = null,
                    )
                }
            }
            val result = SherpaOnnxModelInstaller.downloadAndExtract(app) { raw ->
                mainHandler.post {
                    when (raw) {
                        SherpaOnnxModelInstaller.PROGRESS_INDETERMINATE_DOWNLOAD ->
                            _sherpaUi.update {
                                it.copy(
                                    phase = SherpaPhase.Downloading,
                                    downloadPercent = null,
                                )
                            }
                        SherpaOnnxModelInstaller.PROGRESS_EXTRACTING ->
                            _sherpaUi.update {
                                it.copy(
                                    phase = SherpaPhase.Extracting,
                                    downloadPercent = null,
                                )
                            }
                        else -> {
                            val pct = raw.coerceIn(0, 99)
                            _sherpaUi.update { st ->
                                if (st.phase == SherpaPhase.Extracting) {
                                    st.copy(phase = SherpaPhase.Extracting, downloadPercent = pct)
                                } else {
                                    st.copy(phase = SherpaPhase.Downloading, downloadPercent = pct)
                                }
                            }
                        }
                    }
                }
            }
            result.fold(
                onSuccess = {
                    loadRecognizerFromDisk()
                },
                onFailure = { e ->
                    mainHandler.post {
                        _sherpaUi.update {
                            SherpaTestUiState(
                                phase = SherpaPhase.Error,
                                errorMessage = e.message ?: e.toString(),
                            )
                        }
                    }
                },
            )
        }
    }

    @MainThread
    private fun loadRecognizerFromDisk() {
        viewModelScope.launch {
            _sherpaUi.update { it.copy(phase = SherpaPhase.InitializingEngine, downloadPercent = 100) }
            val loaded = withContext(Dispatchers.Default) {
                runCatching {
                    val modelDir = SherpaOnnxModelInstaller.modelDirectory(getApplication())
                    val files = resolveSherpaOnnxOfflineAsrModelFiles(modelDir)
                        ?: error("Model files are incomplete. Please re-download the model.")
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
                    val old = recognizer
                    recognizer = null
                    old?.release()
                    OfflineRecognizer(assetManager = null, config = config)
                }
            }
            loaded.fold(
                onSuccess = { rec ->
                    recognizer = rec
                    _sherpaUi.update {
                        SherpaTestUiState(
                            phase = SherpaPhase.Ready,
                            downloadPercent = 100,
                            errorMessage = null,
                        )
                    }
                },
                onFailure = { e ->
                    _sherpaUi.update {
                        SherpaTestUiState(
                            phase = SherpaPhase.Error,
                            errorMessage = e.message ?: e.toString(),
                        )
                    }
                },
            )
        }
    }

    /** Call after model already on disk (e.g. returning to screen). */
    fun ensureRecognizerLoadedIfModelPresent() {
        if (!SherpaOnnxModelInstaller.isModelInstalled(getApplication())) return
        if (recognizer != null) {
            _sherpaUi.update {
                if (it.phase != SherpaPhase.Recording) {
                    it.copy(phase = SherpaPhase.Ready, downloadPercent = 100, errorMessage = null)
                } else {
                    it
                }
            }
            return
        }
        loadRecognizerFromDisk()
    }

    fun toggleSherpaRecording(hasRecordAudioPermission: Boolean): Boolean {
        if (!hasRecordAudioPermission) return false
        if (isRecording.get()) {
            stopSherpaRecordingInternal()
            return true
        }
        val rec = recognizer ?: return false
        if (_sherpaUi.value.phase != SherpaPhase.Ready) return false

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
        audioRecord = ar
        ar.startRecording()
        isRecording.set(true)
        _sherpaUi.update {
            it.copy(phase = SherpaPhase.Recording, liveText = "", errorMessage = null)
        }

        recordThread = Thread({
            var acc = FloatArray(sampleRate * 5)
            var accLen = 0
            var lastLiveDecodeUptimeMs = 0L
            val bufferSize = (0.1 * sampleRate).toInt()
            val buffer = ShortArray(bufferSize)
            try {
                while (isRecording.get()) {
                    val n = ar.read(buffer, 0, buffer.size)
                    if (n <= 0) continue
                    if (accLen + n > acc.size) {
                        acc = acc.copyOf((accLen + n) * 2)
                    }
                    var w = accLen
                    for (i in 0 until n) {
                        acc[w++] = buffer[i] / 32768.0f
                    }
                    accLen = w
                    val now = SystemClock.uptimeMillis()
                    if (accLen >= MIN_SAMPLES_FOR_LIVE_DECODE &&
                        now - lastLiveDecodeUptimeMs >= LIVE_DECODE_INTERVAL_MS
                    ) {
                        lastLiveDecodeUptimeMs = now
                        val text = decodeSamples(rec, acc, accLen, sampleRate)
                        mainHandler.post {
                            _sherpaUi.update { st ->
                                st.copy(liveText = text, historyText = "")
                            }
                        }
                    }
                }
                val text = decodeSamples(rec, acc, accLen, sampleRate)
                mainHandler.post {
                    _sherpaUi.update { st ->
                        st.copy(liveText = text, historyText = "")
                    }
                }
            } finally {
            }
        }, "sherpa-asr").also { it.start() }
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

    private fun stopSherpaRecordingInternal() {
        isRecording.set(false)
        try {
            recordThread?.join(2000)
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
        _sherpaUi.update {
            it.copy(phase = SherpaPhase.Ready)
        }
    }

    fun stopSherpaRecording() {
        if (isRecording.get()) {
            stopSherpaRecordingInternal()
        }
    }

    override fun onCleared() {
        super.onCleared()
        isRecording.set(false)
        try {
            recordThread?.join(1500)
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
        recognizer?.release()
        recognizer = null
    }

    companion object {
        private const val LIVE_DECODE_INTERVAL_MS = 450L
        private const val MIN_SAMPLES_FOR_LIVE_DECODE = 8000
    }
}
