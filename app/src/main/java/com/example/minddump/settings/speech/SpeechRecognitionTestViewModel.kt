package com.example.minddump.settings.speech

import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.getEndpointConfig
import com.k2fsa.sherpa.onnx.getFeatureConfig
import java.io.File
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
    private data class TransducerFiles(
        val encoder: File,
        val decoder: File,
        val joiner: File,
        val tokens: File,
    )


    private val mainHandler = Handler(Looper.getMainLooper())
    private val _sherpaUi = MutableStateFlow(SherpaTestUiState())
    val sherpaUi: StateFlow<SherpaTestUiState> = _sherpaUi.asStateFlow()

    private var recognizer: OnlineRecognizer? = null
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
                    val files = resolveTransducerFiles(modelDir)
                        ?: error("Model files are incomplete. Please re-download the model.")
                    val config = OnlineRecognizerConfig(
                        featConfig = getFeatureConfig(sampleRate = 16_000, featureDim = 80),
                        modelConfig = OnlineModelConfig(
                            transducer = OnlineTransducerModelConfig(
                                encoder = files.encoder.absolutePath,
                                decoder = files.decoder.absolutePath,
                                joiner = files.joiner.absolutePath,
                            ),
                            tokens = files.tokens.absolutePath,
                            numThreads = 2,
                            debug = false,
                            provider = "cpu",
                            modelType = "",
                        ),
                        endpointConfig = getEndpointConfig(),
                        enableEndpoint = true,
                        decodingMethod = "greedy_search",
                        ruleFsts = "",
                        ruleFars = "",
                    )
                    val old = recognizer
                    recognizer = null
                    old?.release()
                    OnlineRecognizer(assetManager = null, config = config)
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

    private fun resolveTransducerFiles(modelDir: File): TransducerFiles? {
        val tokens = File(modelDir, "tokens.txt").takeIf { it.isFile && it.length() > 0 } ?: return null
        val decoder = File(modelDir, "decoder-epoch-99-avg-1.onnx")
            .takeIf { it.isFile && it.length() > 0 } ?: return null
        val int8Encoder = File(modelDir, "encoder-epoch-99-avg-1.int8.onnx")
        val int8Joiner = File(modelDir, "joiner-epoch-99-avg-1.int8.onnx")
        if (int8Encoder.isFile && int8Encoder.length() > 0 &&
            int8Joiner.isFile && int8Joiner.length() > 0
        ) {
            return TransducerFiles(
                encoder = int8Encoder,
                decoder = decoder,
                joiner = int8Joiner,
                tokens = tokens,
            )
        }
        val fp32Encoder = File(modelDir, "encoder-epoch-99-avg-1.onnx")
        val fp32Joiner = File(modelDir, "joiner-epoch-99-avg-1.onnx")
        if (fp32Encoder.isFile && fp32Encoder.length() > 0 &&
            fp32Joiner.isFile && fp32Joiner.length() > 0
        ) {
            return TransducerFiles(
                encoder = fp32Encoder,
                decoder = decoder,
                joiner = fp32Joiner,
                tokens = tokens,
            )
        }
        return null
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
            val bufferSize = (0.1 * sampleRate).toInt()
            val buffer = ShortArray(bufferSize)
            val stream = rec.createStream()
            var idx = 0
            var lastCommitted = ""
            try {
                while (isRecording.get()) {
                    val n = ar.read(buffer, 0, buffer.size)
                    if (n <= 0) continue
                    val samples = FloatArray(n) { buffer[it] / 32768.0f }
                    stream.acceptWaveform(samples, sampleRate)
                    while (rec.isReady(stream)) {
                        rec.decode(stream)
                    }
                    val endpoint = rec.isEndpoint(stream)
                    var text = rec.getResult(stream).text
                    if (endpoint) {
                        rec.reset(stream)
                        if (text.isNotBlank()) {
                            lastCommitted = if (lastCommitted.isBlank()) {
                                "$idx: $text"
                            } else {
                                "$lastCommitted\n$idx: $text"
                            }
                            idx++
                            text = ""
                        }
                    }
                    val live = text
                    val hist = lastCommitted
                    mainHandler.post {
                        _sherpaUi.update { st ->
                            st.copy(liveText = live, historyText = hist)
                        }
                    }
                }
            } finally {
                stream.release()
            }
        }, "sherpa-asr").also { it.start() }
        return true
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
}
