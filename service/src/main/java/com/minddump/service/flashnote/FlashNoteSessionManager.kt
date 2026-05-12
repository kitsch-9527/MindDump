package com.minddump.service.flashnote

import android.content.Context
import android.net.Uri
import android.util.Log
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.service.flashnote.data.AttachmentLocalStore
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import com.minddump.service.flashnote.ui.FlashTodoEditorRow
import com.minddump.service.flashnote.voice.VoiceRecognitionManager
import com.minddump.service.flashnote.voice.VoiceRecordingPcmToWav
import com.minddump.service.flashnote.voice.VoiceRecordingWaveformDecoder
import com.minddump.service.VolumeHoldVoiceNotifier
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class FlashNoteSessionManager(
    private val appContext: Context,
    private val capsuleRepository: CapsuleRepository,
    private val sherpaVoice: SherpaOfflineVoiceCapture?,
    initialEditNoteId: String? = null,
    private val enableOverlayAutoSave: Boolean = false,
) {
    private var sourceLabel: String = ""

    fun setSourceLabel(source: String) {
        sourceLabel = source
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = AttachmentLocalStore(appContext)

    // ===== State flows =====

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    private val _todoRows = MutableStateFlow<List<FlashTodoEditorRow>>(emptyList())
    val todoRows: StateFlow<List<FlashTodoEditorRow>> = _todoRows.asStateFlow()

    private var nextClientTodoRowId = -1L
    private fun allocClientTodoRowId(): Long = nextClientTodoRowId--

    private val _noteMediaItems = MutableStateFlow<List<FlashMediaEditorItem>>(emptyList())
    val noteMediaItems: StateFlow<List<FlashMediaEditorItem>> = _noteMediaItems.asStateFlow()

    private val _selectedCapsuleType = MutableStateFlow(CapsuleType.FLASH.name)
    val selectedCapsuleType: StateFlow<String> = _selectedCapsuleType.asStateFlow()

    private val _editorMode = MutableStateFlow(ContentModeValues.NOTE)
    val editorMode: StateFlow<String> = _editorMode.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _voiceWaveform = MutableStateFlow(voiceTraceBaseline())
    val voiceWaveform: StateFlow<FloatArray> = _voiceWaveform.asStateFlow()

    private val _voiceRecordingFileWaveform = MutableStateFlow(FloatArray(0))
    val voiceRecordingFileWaveform: StateFlow<FloatArray> = _voiceRecordingFileWaveform.asStateFlow()

    private val _voiceRecordingPlaybackPath = MutableStateFlow<String?>(null)
    val voiceRecordingPlaybackPath: StateFlow<String?> = _voiceRecordingPlaybackPath.asStateFlow()

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private val _volumeHoldParams = MutableStateFlow(false to -1L)
    val volumeHoldParams: StateFlow<Pair<Boolean, Long>> = _volumeHoldParams.asStateFlow()

    private val _volumeHoldPureEditRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val volumeHoldPureEditRequests: SharedFlow<Unit> = _volumeHoldPureEditRequests.asSharedFlow()

    private val _pendingCapsuleTypeToConfirm = MutableStateFlow<String?>(null)
    val pendingCapsuleTypeToConfirm: StateFlow<String?> = _pendingCapsuleTypeToConfirm.asStateFlow()

    // ===== Internal state =====

    private var rmsSynthPhase: Float = 0f
    private var voiceContributionInSession: Boolean = false
    private var pendingVoiceWavPath: String? = null

    private val overlaySaveMutex = Mutex()
    private val mediaImportMutex = Mutex()
    private var overlayAutoSaveJob: Job? = null
    private var overlayVolumeIdleAutosaveJob: Job? = null
    private var activeNoteId: String? = null
    private var draftNoteIdCreatedThisSession: String? = null
    private var lastOverlayCapsulesFingerprint: String? = null
    private var overlaySessionDiscarded: Boolean = false

    // System ASR fallback
    private var voiceManager: VoiceRecognitionManager? = null
    private var speechRecognizerHostContext: android.content.Context? = null

    fun setSpeechRecognizerHost(context: android.content.Context?) {
        speechRecognizerHostContext = context
    }

    private fun ensureVoiceManager(): VoiceRecognitionManager? {
        if (voiceManager != null) return voiceManager
        voiceManager = VoiceRecognitionManager(
            context = appContext,
            onPartialText = { },
            onFinalText = { text ->
                appendVoiceFinal(text)
                voiceManager?.stopListening()
                endVoiceListeningState()
            },
            onError = {
                voiceManager?.stopListening()
                endVoiceListeningState()
                _errorMessage.value = "语音识别错误"
            },
            onRmsDecibel = { db ->
                if (_isVoiceListening.value) {
                    val v = ((db + 4f) / 10f).coerceIn(0f, 1f)
                    pushVoiceInputLevel(v)
                }
            },
        )
        return voiceManager
    }

    private fun pushVoiceInputLevel(level: Float) {
        if (!_isVoiceListening.value) return
        val v = level.coerceIn(0f, 1f)
        if (v <= 0f) return
        val samples = FloatArray(32)
        var phase = rmsSynthPhase
        val amp = (0.05f + 0.95f * v).coerceIn(0f, 1f)
        for (i in samples.indices) {
            phase += (0.22f + 0.58f * v)
            samples[i] = (kotlin.math.sin(phase.toDouble()).toFloat() * amp).coerceIn(-1f, 1f)
        }
        rmsSynthPhase = phase
        pushVoicePcmSamples(samples)
    }

    // Volume hold voice
    private var volumeHoldVoiceRequested: Boolean = false
    private var volumeHoldSessionId: Long = -1L
    private var overlayVolumeHoldActive: Boolean = false
    private var volumeHoldDraftPrefix: String = ""
    private var volumeHoldPcmTemp: File? = null
    private var volumeHoldReleaseCollectJob: Job? = null
    private var volumeHoldAutoRecordArmMs: Long = 0L
    private val volumeHoldKeyReleasedBeforeRecording = java.util.concurrent.atomic.AtomicBoolean(false)
    private val volumeHoldStartGate = Any()

    // Load initial edit draft if editing an existing capsule
    init {
        val id = initialEditNoteId
        if (id != null) {
            scope.launch {
                val capsule = capsuleRepository.getById(id) ?: return@launch
                _draft.value = capsule.content
                _selectedCapsuleType.value = capsule.capsuleType
                _editorMode.value = capsule.contentMode
                if (capsule.contentMode == ContentModeValues.TODO) {
                    val todos = capsuleRepository.listTodoItemsSync(id)
                    if (todos.isNotEmpty()) {
                        _todoRows.value = todos.map {
                            FlashTodoEditorRow(it.id, it.id, it.content, it.isDone)
                        }
                        syncDraftFromTodoRows()
                    }
                } else {
                    val media = capsuleRepository.listMediaItemsSync(id)
                    _noteMediaItems.value = media.mapIndexed { i, m ->
                        FlashMediaEditorItem(
                            id = m.id, uri = m.uri, mimeType = m.mimeType,
                            sortOrder = i, isPersisted = true, altText = "图片${i + 1}",
                            width = m.width, height = m.height, sizeBytes = m.sizeBytes,
                            remotePath = m.remotePath,
                        )
                    }
                    scheduleDecodeRecordingWaveform(capsule.voiceRecordingPath)
                }
            }
        }
        val sv = sherpaVoice
        if (sv != null) {
            scope.launch(Dispatchers.Default) { sv.ensureEngineLoaded() }
        }
    }

    // ===== Input methods =====

    fun onDraftChange(text: String) {
        if (_editorMode.value == ContentModeValues.TODO) return
        _draft.value = text
        _errorMessage.value = null
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    fun onSelectedCapsuleTypeChange(type: String) {
        if (!isKnownCapsuleTypeForUi(type)) return
        if (type == CapsuleType.TODO.name && _editorMode.value == ContentModeValues.NOTE) {
            if (_noteMediaItems.value.isNotEmpty()) {
                _pendingCapsuleTypeToConfirm.value = type
                _errorMessage.value = null
                return
            }
        }
        _pendingCapsuleTypeToConfirm.value = null
        applyCapsuleTypeChange(type)
    }

    fun confirmSwitchNoteToTodoAndClearMedia() {
        val p = _pendingCapsuleTypeToConfirm.value ?: return
        if (p != CapsuleType.TODO.name) return
        _pendingCapsuleTypeToConfirm.value = null
        _noteMediaItems.value = emptyList()
        applyCapsuleTypeChange(p)
    }

    fun dismissPendingTypeConfirm() {
        _pendingCapsuleTypeToConfirm.value = null
    }

    val requiresNoteToTodoMediaConfirm: Boolean
        get() = _pendingCapsuleTypeToConfirm.value == CapsuleType.TODO.name &&
            _noteMediaItems.value.isNotEmpty()

    private fun applyCapsuleTypeChange(type: String) {
        val prev = _selectedCapsuleType.value
        val prevMode = _editorMode.value
        if (prev == CapsuleType.TODO.name && type != CapsuleType.TODO.name) {
            val merged = _todoRows.value.joinToString("\n") { it.text }.trimEnd()
            if (merged.isNotEmpty()) _draft.value = merged
            _todoRows.value = emptyList()
        }
        _selectedCapsuleType.value = type
        _editorMode.value = if (type == CapsuleType.TODO.name)
            ContentModeValues.TODO else ContentModeValues.NOTE
        _errorMessage.value = null
        if (type == CapsuleType.TODO.name && prev != CapsuleType.TODO.name) {
            ensureTodoRowsFromDraftOrBlank()
        }
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    private fun ensureTodoRowsFromDraftOrBlank() {
        if (_todoRows.value.isNotEmpty()) return
        val lines = _draft.value.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        _todoRows.value = if (lines.isEmpty()) {
            listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, "", false))
        } else {
            lines.map { FlashTodoEditorRow(allocClientTodoRowId(), null, it, false) }
        }
        syncDraftFromTodoRows()
    }

    fun onTodoRowTextChange(rowId: Long, text: String) {
        _todoRows.update { list -> list.map { if (it.rowId == rowId) it.copy(text = text) else it } }
        syncDraftFromTodoRows()
        _errorMessage.value = null
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    fun onTodoRowToggle(rowId: Long) {
        _todoRows.update { list ->
            list.map { if (it.rowId == rowId && it.text.isNotBlank()) it.copy(isDone = !it.isDone) else it }
        }
        _errorMessage.value = null
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    fun onAddTodoRow() {
        _todoRows.update { it + FlashTodoEditorRow(allocClientTodoRowId(), null, "", false) }
        syncDraftFromTodoRows()
        _errorMessage.value = null
    }

    private fun syncDraftFromTodoRows() {
        _draft.value = _todoRows.value.joinToString("\n") { it.text }
    }

    // ===== Media =====

    fun onAddPickedMedia(uris: List<Uri>) {
        if (_editorMode.value == ContentModeValues.TODO) return
        if (uris.isEmpty()) return
        scope.launch {
            mediaImportMutex.withLock {
                val existing = _noteMediaItems.value
                val additions = withContext(Dispatchers.IO) {
                    buildList {
                        for (uri in uris) {
                            store.importFromUri(uri).fold(
                                onSuccess = { data ->
                                    val nextOrder = existing.size + size
                                    add(
                                        FlashMediaEditorItem(
                                            id = null, tempRef = data.relativePath,
                                            uri = data.fileUri, mimeType = data.mimeType,
                                            sortOrder = nextOrder, isPersisted = false,
                                            altText = "图片${nextOrder + 1}",
                                            sizeBytes = data.sizeBytes,
                                        ),
                                    )
                                },
                                onFailure = { e -> Log.w(TAG, "import media failed for $uri", e) },
                            )
                        }
                    }
                }
                if (additions.isEmpty()) return@withLock
                _noteMediaItems.value = (existing + additions).mapIndexed { idx, item ->
                    item.copy(sortOrder = idx)
                }
                _errorMessage.value = null
            }
        }
    }

    fun onRemoveMedia(item: FlashMediaEditorItem) {
        _noteMediaItems.value = _noteMediaItems.value
            .filterNot { it.id == item.id && it.tempRef == item.tempRef && it.uri == item.uri }
            .mapIndexed { i, m -> m.copy(sortOrder = i) }
        _errorMessage.value = null
    }

    fun onReorderMedia(fromIndex: Int, toIndex: Int) {
        val c = _noteMediaItems.value.toMutableList()
        if (fromIndex !in c.indices || toIndex !in c.indices || fromIndex == toIndex) return
        val moved = c.removeAt(fromIndex)
        c.add(toIndex, moved)
        _noteMediaItems.value = c.mapIndexed { i, m -> m.copy(sortOrder = i) }
        _errorMessage.value = null
    }

    // ===== Voice =====

    fun onVoiceToggle() {
        if (_isVoiceListening.value) {
            if (volumeHoldCaptureActive()) {
                onVolumeHoldKeyReleased()
            } else {
                sherpaVoice?.stopRecording()
                voiceManager?.stopListening()
                endVoiceListeningState()
            }
            return
        }
        _errorMessage.value = null
        val sv = sherpaVoice
        if (sv != null) {
            scope.launch {
                if (!sv.ensureEngineLoaded()) {
                    startSystemVoiceRecognizer()
                    return@launch
                }
                val pcmTap = File(voiceCapturesDir(), "tap_${System.currentTimeMillis()}.pcm")
                val started = sv.startRecording(
                    onPartialText = { },
                    onFinalText = { text ->
                        appendVoiceFinal(text)
                        sv.stopRecording()
                        endVoiceListeningState()
                        finalizeTapVoicePcmToWavAsync(pcmTap)
                    },
                    onError = {
                        sv.stopRecording()
                        endVoiceListeningState()
                        pcmTap.delete()
                        _errorMessage.value = "语音识别错误"
                    },
                    onInputPcmSamples = { samples -> pushVoicePcmSamples(samples) },
                    pcmPreviewSamples = VOICE_PCM_PREVIEW_POINTS,
                    pcmOutputFile = pcmTap,
                )
                if (started) beginVoiceListeningState()
                else { pcmTap.delete(); startSystemVoiceRecognizer() }
            }
            return
        }
        startSystemVoiceRecognizer()
    }

    private fun startSystemVoiceRecognizer() {
        val manager = ensureVoiceManager() ?: run {
            _errorMessage.value = "语音识别无法使用"
            return
        }
        if (!manager.isAvailable()) {
            _errorMessage.value = "语音识别不可用"
            return
        }
        val host = speechRecognizerHostContext ?: appContext
        if (!manager.startListening(host)) {
            _errorMessage.value = "语音识别无法启动"
            return
        }
        beginVoiceListeningState()
    }

    // ===== Volume Hold Voice =====

    fun setVolumeHoldAutoRecordArmMs(ms: Long) {
        volumeHoldAutoRecordArmMs = ms.coerceIn(0L, MAX_VOLUME_HOLD_AUTORECORD_ARM_MS)
    }

    fun bindVolumeHoldSession(requested: Boolean, sessionId: Long) {
        volumeHoldReleaseCollectJob?.cancel()
        volumeHoldReleaseCollectJob = null
        volumeHoldKeyReleasedBeforeRecording.set(false)
        volumeHoldVoiceRequested = requested && sessionId > 0L
        volumeHoldSessionId = if (volumeHoldVoiceRequested) sessionId else -1L
        _volumeHoldParams.value = volumeHoldVoiceRequested to volumeHoldSessionId
        if (!volumeHoldVoiceRequested || !enableOverlayAutoSave) return
        volumeHoldReleaseCollectJob = scope.launch {
            if (VolumeHoldVoiceNotifier.consumeKeyUpIfMatches(volumeHoldSessionId)) {
                val active = synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }
                if (active) onVolumeHoldKeyReleased()
                else markHoldKeyUpBeforeRecording()
            }
            VolumeHoldVoiceNotifier.volumeKeyReleased.collect { sid ->
                if (sid == volumeHoldSessionId) {
                    val active = synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }
                    if (active) onVolumeHoldKeyReleased()
                    else markHoldKeyUpBeforeRecording()
                }
            }
        }
    }

    fun startVolumeHoldVoiceCapture() {
        if (!enableOverlayAutoSave || !volumeHoldVoiceRequested) return
        if (_editorMode.value != ContentModeValues.NOTE) {
            _errorMessage.value = "仅笔记模式支持按住说话"
            return
        }
        val sv = sherpaVoice ?: run { _errorMessage.value = "语音识别无法使用"; return }
        if (!sv.isModelInstalled()) { _errorMessage.value = "语音模型未安装"; return }
        if (volumeHoldCaptureActive()) return

        // Clear stale key-up-before-recording flag. This function is only
        // called when volumeHoldAutoRecordArmMs > 0 (see launchFlashNoteActivity
        // and bindVolumeHoldSession), meaning the user wants auto-record after
        // the arm delay regardless of key state. Key-up always happens before
        // the overlay activity is fully created, so aborting is always wrong.
        volumeHoldKeyReleasedBeforeRecording.set(false)
        val arm = volumeHoldAutoRecordArmMs

        scope.launch {
            val engineLoadJob = scope.launch(Dispatchers.Default) { sv.ensureEngineLoaded() }
            if (arm > 0L) delay(arm)
            if (abortHoldIfKeyReleased()) { engineLoadJob.cancel(); return@launch }

            val committed = synchronized(volumeHoldStartGate) {
                if (volumeHoldKeyReleasedBeforeRecording.getAndSet(false)) false
                else { overlayVolumeHoldActive = true; true }
            }
            if (!committed) { _volumeHoldPureEditRequests.tryEmit(Unit); return@launch }

            voiceContributionInSession = true
            volumeHoldDraftPrefix = _draft.value
            val pcm = File(voiceCapturesDir(), "hold_${System.currentTimeMillis()}.pcm")
            volumeHoldPcmTemp = pcm
            beginVoiceListeningState()
            _errorMessage.value = null

            val started = sv.startContinuousRecording(
                pcmOutputFile = pcm,
                onPartialText = { display ->
                    _draft.value = mergeHoldDisplay(volumeHoldDraftPrefix, display)
                    _errorMessage.value = null
                    scheduleOverlayAutoSave(); scheduleVolumeKeyIdleAutosave()
                },
                onError = {
                    synchronized(volumeHoldStartGate) { overlayVolumeHoldActive = false }
                    endVoiceListeningState(); cancelHoldPcmScratch()
                    _errorMessage.value = "语音识别错误"
                },
                onInputPcmSamples = { samples -> pushVoicePcmSamples(samples) },
                pcmPreviewSamples = VOICE_PCM_PREVIEW_POINTS,
                allowStartBeforeEngineReady = true,
            )
            if (!started) {
                engineLoadJob.cancel()
                synchronized(volumeHoldStartGate) { overlayVolumeHoldActive = false }
                endVoiceListeningState(); cancelHoldPcmScratch()
                _errorMessage.value = "语音无法启动"
            }
        }
    }

    fun onVolumeHoldKeyReleased() {
        if (!enableOverlayAutoSave || !volumeHoldVoiceRequested) return
        synchronized(volumeHoldStartGate) {
            if (!overlayVolumeHoldActive) return
            overlayVolumeHoldActive = false
        }
        sherpaVoice?.stopRecording()
        endVoiceListeningState()
        val pcm = volumeHoldPcmTemp
        volumeHoldPcmTemp = null
        if (pcm == null || !pcm.isFile) return
        scope.launch(Dispatchers.Default) {
            try {
                if (pcm.length() < 1600L) { pcm.delete(); return@launch }
                val wav = File(pcm.parent, pcm.nameWithoutExtension + ".wav")
                VoiceRecordingPcmToWav.convertPcm16MonoToWav(pcm, wav, 16_000)
                    .onFailure { pcm.delete(); return@launch }
                val id = activeNoteId ?: draftNoteIdCreatedThisSession
                if (id != null) capsuleRepository.updateVoiceRecordingPath(id, wav.absolutePath)
                else pendingVoiceWavPath = wav.absolutePath
                scheduleDecodeRecordingWaveform(wav.absolutePath)
            } catch (_: Exception) { pcm.delete() }
        }
    }

    private fun markHoldKeyUpBeforeRecording() {
        val signal = synchronized(volumeHoldStartGate) {
            if (!overlayVolumeHoldActive) { volumeHoldKeyReleasedBeforeRecording.set(true); true }
            else false
        }
        if (signal) _volumeHoldPureEditRequests.tryEmit(Unit)
    }

    private fun abortHoldIfKeyReleased(): Boolean {
        val r = synchronized(volumeHoldStartGate) { volumeHoldKeyReleasedBeforeRecording.getAndSet(false) }
        if (r) _volumeHoldPureEditRequests.tryEmit(Unit)
        return r
    }

    private fun volumeHoldCaptureActive(): Boolean =
        synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }

    private fun mergeHoldDisplay(prefix: String, transcript: String): String {
        val t = transcript.trim()
        if (t.isEmpty()) return prefix
        val p = prefix.trimEnd()
        return if (p.isEmpty()) t else "$p $t"
    }

    private fun appendVoiceFinal(text: String) {
        val chunk = text.trim()
        if (chunk.isEmpty()) return
        voiceContributionInSession = true
        if (_editorMode.value == ContentModeValues.TODO) {
            _todoRows.update { rows ->
                when {
                    rows.isEmpty() -> listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, chunk, false))
                    rows.last().text.isBlank() -> rows.dropLast(1) + rows.last().copy(text = chunk)
                    else -> rows + FlashTodoEditorRow(allocClientTodoRowId(), null, chunk, false)
                }
            }
            syncDraftFromTodoRows()
            _errorMessage.value = null
            scheduleOverlayAutoSave(); scheduleVolumeKeyIdleAutosave()
            return
        }
        val p = _draft.value.trimEnd()
        _draft.value = if (p.isEmpty()) chunk else "$p $chunk"
        _errorMessage.value = null
        scheduleOverlayAutoSave(); scheduleVolumeKeyIdleAutosave()
    }

    // ===== Waveform =====

    private fun beginVoiceListeningState() { resetVoiceWaveform(); _isVoiceListening.value = true }
    private fun endVoiceListeningState() { _isVoiceListening.value = false; resetVoiceWaveform() }
    private fun resetVoiceWaveform() { _voiceWaveform.value = voiceTraceBaseline(); rmsSynthPhase = 0f }
    private fun voiceTraceBaseline() = FloatArray(VOICE_WAVE_POINT_COUNT) { 0f }

    private fun pushVoicePcmSamples(samples: FloatArray) {
        if (!_isVoiceListening.value || samples.isEmpty()) return
        _voiceWaveform.update { prev ->
            if (prev.size != VOICE_WAVE_POINT_COUNT) return@update voiceTraceBaseline()
            val out = FloatArray(prev.size)
            val cc = samples.size.coerceAtMost(prev.size)
            val shift = prev.size - cc
            if (shift > 0) System.arraycopy(prev, cc, out, 0, shift)
            for (i in 0 until cc) out[shift + i] = samples[i].coerceIn(-1f, 1f)
            out
        }
    }

    private fun finalizeTapVoicePcmToWavAsync(pcm: File) {
        scope.launch(Dispatchers.Default) {
            try {
                if (pcm.length() < 1600L) { pcm.delete(); return@launch }
                val wav = File(pcm.parent, pcm.nameWithoutExtension + ".wav")
                VoiceRecordingPcmToWav.convertPcm16MonoToWav(pcm, wav, 16_000)
                    .onFailure { pcm.delete(); return@launch }
                val id = activeNoteId ?: draftNoteIdCreatedThisSession
                if (id != null) capsuleRepository.updateVoiceRecordingPath(id, wav.absolutePath)
                else pendingVoiceWavPath = wav.absolutePath
                scheduleDecodeRecordingWaveform(wav.absolutePath)
            } catch (_: Exception) { pcm.delete() }
        }
    }

    private fun scheduleDecodeRecordingWaveform(path: String?) {
        if (path.isNullOrBlank()) {
            scope.launch(Dispatchers.Main.immediate) {
                _voiceRecordingPlaybackPath.value = null
                _voiceRecordingFileWaveform.value = FloatArray(0)
            }
            return
        }
        scope.launch(Dispatchers.Default) {
            val pcm = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(path, VOICE_WAVE_POINT_COUNT)
            withContext(Dispatchers.Main.immediate) {
                _voiceRecordingPlaybackPath.value = path.takeIf { File(it).isFile }
                _voiceRecordingFileWaveform.value = pcm
            }
        }
    }

    private fun voiceCapturesDir() = File(appContext.filesDir, "voice_captures").apply { mkdirs() }

    private fun stopVolumeHoldForReset() {
        val was = synchronized(volumeHoldStartGate) { val a = overlayVolumeHoldActive; overlayVolumeHoldActive = false; a }
        if (was) sherpaVoice?.stopRecording()
        cancelHoldPcmScratch()
    }

    private fun cancelHoldPcmScratch() { volumeHoldPcmTemp?.delete(); volumeHoldPcmTemp = null }

    // ===== Auto-save =====

    private fun scheduleOverlayAutoSave() {
        if (!enableOverlayAutoSave) return
        overlayAutoSaveJob?.cancel()
        overlayAutoSaveJob = scope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            overlaySaveMutex.withLock { persistOverlayDraft() }
        }
    }

    private fun scheduleVolumeKeyIdleAutosave() {
        if (!enableOverlayAutoSave) return
        overlayVolumeIdleAutosaveJob?.cancel()
        overlayVolumeIdleAutosaveJob = null
        if (trimmedNonBlank(_draft.value) == null) return
        overlayVolumeIdleAutosaveJob = scope.launch {
            delay(IDLE_AUTOSAVE_MS)
            overlaySaveMutex.withLock { persistOverlayDraft() }
        }
    }

    suspend fun flushOverlayDraftNow() {
        if (!enableOverlayAutoSave || overlaySessionDiscarded) return
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        overlaySaveMutex.withLock { persistOverlayDraft() }
    }

    suspend fun discardOverlaySessionIfNeeded() {
        if (!enableOverlayAutoSave) return
        overlaySessionDiscarded = true
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        overlaySaveMutex.withLock {
            val id = draftNoteIdCreatedThisSession ?: return@withLock
            capsuleRepository.deleteHardById(id)
            activeNoteId = null; draftNoteIdCreatedThisSession = null
            lastOverlayCapsulesFingerprint = null
            _noteMediaItems.value = emptyList(); _pendingCapsuleTypeToConfirm.value = null
        }
    }

    suspend fun resetSessionForNewTrigger() {
        if (!enableOverlayAutoSave) return
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        volumeHoldReleaseCollectJob?.cancel()
        volumeHoldReleaseCollectJob = null
        volumeHoldKeyReleasedBeforeRecording.set(false)
        stopVolumeHoldForReset()
        sherpaVoice?.stopRecording()
        endVoiceListeningState()
        voiceContributionInSession = false
        overlaySaveMutex.withLock {
            overlaySessionDiscarded = false
            activeNoteId = null; draftNoteIdCreatedThisSession = null
            lastOverlayCapsulesFingerprint = null
            _draft.value = ""; _todoRows.value = emptyList(); _noteMediaItems.value = emptyList()
            _errorMessage.value = null; _selectedCapsuleType.value = CapsuleType.FLASH.name
            _editorMode.value = ContentModeValues.NOTE; _pendingCapsuleTypeToConfirm.value = null
        }
        pendingVoiceWavPath = null
        scheduleDecodeRecordingWaveform(null)
    }

    private suspend fun persistOverlayDraft() {
        val mode = _editorMode.value
        val ctype = _selectedCapsuleType.value
        val inputMethod = resolveInputMethod()
        val id = activeNoteId

        if (mode == ContentModeValues.NOTE) { if (trimmedNonBlank(_draft.value) == null) return }
        else if (todoLineDrafts().isEmpty()) return

        val fp = buildFingerprint()
        if (fp == lastOverlayCapsulesFingerprint && id != null) return

        when (mode) {
            ContentModeValues.TODO -> {
                val lines = todoLineDrafts()
                if (lines.isEmpty()) return
                if (id == null) {
                    capsuleRepository.insertTodoCapsule(lines, ctype, inputMethod, sourceLabel)
                        .onSuccess { nid -> markPersisted(nid, fp, ContentModeValues.TODO) }
                } else {
                    capsuleRepository.replaceTodoItems(id, lines, ctype)
                        .onSuccess { markPersisted(id, fp, ContentModeValues.TODO) }
                }
            }
            ContentModeValues.NOTE -> {
                capsuleRepository.upsertDraft(id, _draft.value, ctype, inputMethod, sourceLabel)
                    .onSuccess { nid ->
                        if (nid != null) { markPersisted(nid, fp, ContentModeValues.NOTE); attachPendingVoice(nid) }
                    }
            }
        }
    }

    private fun markPersisted(resolvedId: String, fingerprint: String, storedMode: String) {
        activeNoteId = resolvedId
        if (draftNoteIdCreatedThisSession == null) draftNoteIdCreatedThisSession = resolvedId
        lastOverlayCapsulesFingerprint = fingerprint
        attachPendingVoice(resolvedId)
    }

    private fun attachPendingVoice(capsuleId: String) {
        val p = pendingVoiceWavPath ?: return
        scope.launch(Dispatchers.IO) {
            capsuleRepository.updateVoiceRecordingPath(capsuleId, p)
                .onSuccess { pendingVoiceWavPath = null }
        }
    }

    private fun buildFingerprint(): String {
        val mode = _editorMode.value
        val type = _selectedCapsuleType.value
        return if (mode == ContentModeValues.TODO) {
            "mode=$mode;type=$type;rows=${_todoRows.value.joinToString("|") { "${it.text.trim()}::${it.isDone}" }}"
        } else {
            "mode=$mode;type=$type;draft=${_draft.value.trim()};media=${
                _noteMediaItems.value.joinToString("|") { item ->
                    val t = item.tempRef?.takeIf { it.isNotBlank() } ?: item.id?.toString().orEmpty()
                    "${item.uri}#$t#${item.sortOrder}"
                }
            }"
        }
    }

    private fun todoLineDrafts() = _todoRows.value
        .map { TodoLineDraft(text = it.text.trim(), isDone = it.isDone) }
        .filter { it.text.isNotEmpty() }

    private fun resolveInputMethod() =
        if (voiceContributionInSession) InputMethodValues.MIXED else InputMethodValues.MANUAL

    // ===== Cleanup =====

    fun dispose() {
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        volumeHoldReleaseCollectJob?.cancel()
        volumeHoldReleaseCollectJob = null
        stopVolumeHoldForReset()
        sherpaVoice?.stopRecording()
        voiceManager?.stopListening()
        voiceManager = null
        scope.cancel()
    }

    companion object {
        private const val TAG = "FlashNoteSessionMgr"
        private const val AUTOSAVE_DEBOUNCE_MS = 600L
        private const val IDLE_AUTOSAVE_MS = 180_000L
        private const val MAX_VOLUME_HOLD_AUTORECORD_ARM_MS = 5000L
        const val VOICE_WAVE_POINT_COUNT = 960
        private const val VOICE_PCM_PREVIEW_POINTS = 48
    }
}

private fun trimmedNonBlank(raw: String): String? {
    val t = raw.trim()
    return t.takeIf { it.isNotEmpty() }
}

private fun isKnownCapsuleTypeForUi(value: String): Boolean = CapsuleType.isValid(value)
