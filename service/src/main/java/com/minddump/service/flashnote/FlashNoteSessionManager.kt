package com.minddump.service.flashnote

import android.content.Context
import android.net.Uri
import android.util.Log
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.data.MediaDraft
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.media.AttachmentStore
import com.minddump.core.voice.VoiceCapture
import com.minddump.service.flashnote.ui.FlashMediaEditorItem
import com.minddump.service.flashnote.ui.FlashTodoEditorRow
import com.minddump.core.voice.VoicePcmHelper
import com.minddump.service.flashnote.voice.VoiceRecognitionManager
import com.minddump.service.flashnote.voice.VoiceRecordingWaveformDecoder
import com.minddump.core.trigger.data.VolumeSessionBus
import com.minddump.core.trigger.domain.VolumeGestureEvent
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
    private val attachmentStore: AttachmentStore,
    private val voiceCapture: VoiceCapture?,
    initialEditNoteId: String? = null,
    private val enableOverlayAutoSave: Boolean = false,
) {
    private var sourceLabel: String = ""

    fun setSourceLabel(source: String) {
        sourceLabel = source
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // ===== Single consolidated state =====

    private val _state = MutableStateFlow(FlashNoteUiState())
    val uiState: StateFlow<FlashNoteUiState> = _state.asStateFlow()

    // ===== Events (SharedFlow, not part of state) =====

    private val _volumeHoldPureEditRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val volumeHoldPureEditRequests: SharedFlow<Unit> = _volumeHoldPureEditRequests.asSharedFlow()

    // ===== Internal state (not exposed as StateFlow) =====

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

    // ===== Private helpers for derived state reads =====

    private fun s() = _state.value

    val requiresNoteToTodoMediaConfirm: Boolean
        get() = s().pendingCapsuleTypeToConfirm == CapsuleType.TODO.name &&
            s().noteMediaItems.isNotEmpty()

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
                _state.update { it.copy(errorMessage = "语音识别错误") }
            },
            onRmsDecibel = { db ->
                if (s().isVoiceRecording) {
                    val v = ((db + 4f) / 10f).coerceIn(0f, 1f)
                    pushVoiceInputLevel(v)
                }
            },
        )
        return voiceManager
    }

    private fun pushVoiceInputLevel(level: Float) {
        if (!s().isVoiceRecording) return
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
                _state.update {
                    it.copy(
                        draft = capsule.content,
                        capsuleType = CapsuleType.fromDbValue(capsule.capsuleType)?.name ?: capsule.capsuleType,
                        editorMode = capsule.contentMode,
                    )
                }
                if (capsule.contentMode == ContentModeValues.TODO) {
                    val todos = capsuleRepository.listTodoItemsSync(id)
                    if (todos.isNotEmpty()) {
                        _state.update { it.copy(
                            todoRows = todos.map { row ->
                                FlashTodoEditorRow(row.id, row.id, row.content, row.isDone)
                            },
                        )}
                        syncDraftFromTodoRows()
                    }
                } else {
                    val media = capsuleRepository.listMediaItemsSync(id)
                    _state.update { it.copy(
                        noteMediaItems = media.mapIndexed { i, m ->
                            FlashMediaEditorItem(
                                id = m.id, uri = m.uri, mimeType = m.mimeType,
                                sortOrder = i, isPersisted = true, altText = "图片${i + 1}",
                                width = m.width, height = m.height, sizeBytes = m.sizeBytes,
                            )
                        },
                    )}
                    scheduleDecodeRecordingWaveform(capsule.voiceRecordingPath)
                }
            }
        }
        val sv = voiceCapture
        if (sv != null) {
            scope.launch(Dispatchers.Default) { sv.ensureEngineLoaded() }
        }
    }

    // ===== Input methods =====

    fun onDraftChange(text: String) {
        if (s().editorMode == ContentModeValues.TODO) return
        _state.update { it.copy(draft = text, errorMessage = null) }
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    fun onSelectedCapsuleTypeChange(type: String) {
        if (!isKnownCapsuleTypeForUi(type)) return
        if (type == CapsuleType.TODO.name && s().editorMode == ContentModeValues.NOTE) {
            if (s().noteMediaItems.isNotEmpty()) {
                _state.update { it.copy(pendingCapsuleTypeToConfirm = type, errorMessage = null) }
                return
            }
        }
        _state.update { it.copy(pendingCapsuleTypeToConfirm = null) }
        applyCapsuleTypeChange(type)
    }

    fun confirmSwitchNoteToTodoAndClearMedia() {
        val p = s().pendingCapsuleTypeToConfirm ?: return
        if (p != CapsuleType.TODO.name) return
        _state.update { it.copy(pendingCapsuleTypeToConfirm = null, noteMediaItems = emptyList()) }
        applyCapsuleTypeChange(p)
    }

    fun dismissPendingTypeConfirm() {
        _state.update { it.copy(pendingCapsuleTypeToConfirm = null) }
    }

    private fun applyCapsuleTypeChange(type: String) {
        val prev = s().capsuleType
        val prevMode = s().editorMode
        if (prev == CapsuleType.TODO.name && type != CapsuleType.TODO.name) {
            val merged = s().todoRows.joinToString("\n") { it.text }.trimEnd()
            if (merged.isNotEmpty()) {
                _state.update { it.copy(draft = merged, todoRows = emptyList()) }
            }
        }
        val newMode = if (type == CapsuleType.TODO.name) ContentModeValues.TODO else ContentModeValues.NOTE
        _state.update {
            it.copy(
                capsuleType = type,
                editorMode = newMode,
                errorMessage = null,
            )
        }
        if (type == CapsuleType.TODO.name && prev != CapsuleType.TODO.name) {
            ensureTodoRowsFromDraftOrBlank()
        }
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    private fun ensureTodoRowsFromDraftOrBlank() {
        if (s().todoRows.isNotEmpty()) return
        val lines = s().draft.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        _state.update {
            it.copy(
                todoRows = if (lines.isEmpty()) {
                    listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, "", false))
                } else {
                    lines.map { FlashTodoEditorRow(allocClientTodoRowId(), null, it, false) }
                },
            )
        }
        syncDraftFromTodoRows()
    }

    private var nextClientTodoRowId = -1L
    private fun allocClientTodoRowId(): Long = nextClientTodoRowId--

    fun onTodoRowTextChange(rowId: Long, text: String) {
        _state.update { st ->
            val rows = st.todoRows.map { if (it.rowId == rowId) it.copy(text = text) else it }
            st.copy(todoRows = rows, errorMessage = null)
        }
        syncDraftFromTodoRows()
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    fun onTodoRowToggle(rowId: Long) {
        _state.update { st ->
            val rows = st.todoRows.map {
                if (it.rowId == rowId && it.text.isNotBlank()) it.copy(isDone = !it.isDone) else it
            }
            st.copy(todoRows = rows, errorMessage = null)
        }
        scheduleOverlayAutoSave()
        scheduleVolumeKeyIdleAutosave()
    }

    fun onAddTodoRow() {
        _state.update { st ->
            st.copy(
                todoRows = st.todoRows + FlashTodoEditorRow(allocClientTodoRowId(), null, "", false),
                errorMessage = null,
            )
        }
        syncDraftFromTodoRows()
    }

    private fun syncDraftFromTodoRows() {
        _state.update { it.copy(draft = it.todoRows.joinToString("\n") { it.text }) }
    }

    // ===== Media =====

    fun onAddPickedMedia(uris: List<Uri>) {
        if (s().editorMode == ContentModeValues.TODO) return
        if (uris.isEmpty()) return
        scope.launch {
            mediaImportMutex.withLock {
                val existing = s().noteMediaItems
                val additions = withContext(Dispatchers.IO) {
                    buildList {
                        for (uri in uris) {
                            val resolver = appContext.contentResolver
                            val mime = resolver.getType(uri) ?: "image/jpeg"
                            val input = resolver.openInputStream(uri)
                            if (input == null) {
                                Log.w(TAG, "cannot open stream for $uri")
                                continue
                            }
                            attachmentStore.stage(input, mime).fold(
                                onSuccess = { staged ->
                                    val nextOrder = existing.size + size
                                    add(
                                        FlashMediaEditorItem(
                                            id = null, tempRef = staged.relativePath,
                                            uri = staged.fileUri, mimeType = staged.mimeType,
                                            sortOrder = nextOrder, isPersisted = false,
                                            altText = "图片${nextOrder + 1}",
                                            sizeBytes = staged.sizeBytes,
                                        ),
                                    )
                                },
                                onFailure = { e -> Log.w(TAG, "import media failed for $uri", e) },
                            )
                        }
                    }
                }
                if (additions.isEmpty()) return@withLock
                _state.update { st ->
                    val merged = (existing + additions).mapIndexed { idx, item ->
                        item.copy(sortOrder = idx)
                    }
                    st.copy(noteMediaItems = merged, errorMessage = null)
                }
            }
        }
    }

    fun onRemoveMedia(item: FlashMediaEditorItem) {
        _state.update { st ->
            st.copy(
                noteMediaItems = st.noteMediaItems
                    .filterNot { it.id == item.id && it.tempRef == item.tempRef && it.uri == item.uri }
                    .mapIndexed { i, m -> m.copy(sortOrder = i) },
                errorMessage = null,
            )
        }
    }

    fun onReorderMedia(fromIndex: Int, toIndex: Int) {
        _state.update { st ->
            val c = st.noteMediaItems.toMutableList()
            if (fromIndex !in c.indices || toIndex !in c.indices || fromIndex == toIndex) return@update st
            val moved = c.removeAt(fromIndex)
            c.add(toIndex, moved)
            st.copy(
                noteMediaItems = c.mapIndexed { i, m -> m.copy(sortOrder = i) },
                errorMessage = null,
            )
        }
    }

    // ===== Voice =====

    fun onVoiceToggle() {
        if (s().isVoiceRecording) {
            if (volumeHoldCaptureActive()) {
                onVolumeHoldKeyReleased()
            } else {
                voiceCapture?.stopRecording()
                voiceManager?.stopListening()
                endVoiceListeningState()
            }
            return
        }
        _state.update { it.copy(errorMessage = null) }
        val sv = voiceCapture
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
                        _state.update { it.copy(errorMessage = "语音识别错误") }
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
            _state.update { it.copy(errorMessage = "语音识别无法使用") }
            return
        }
        if (!manager.isAvailable()) {
            _state.update { it.copy(errorMessage = "语音识别不可用") }
            return
        }
        val host = speechRecognizerHostContext ?: appContext
        if (!manager.startListening(host)) {
            _state.update { it.copy(errorMessage = "语音识别无法启动") }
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
        _state.update { it.copy(
            volumeHoldVoiceRequested = volumeHoldVoiceRequested,
            volumeHoldSessionId = if (volumeHoldVoiceRequested) sessionId else -1L,
        )}
        if (!volumeHoldVoiceRequested || !enableOverlayAutoSave) return
        // P1 FSM：按键释放经 VolumeSessionBus.KeyUp 广播（R-04 单会话由 FSM 仲裁，无需 id 匹配）
        volumeHoldReleaseCollectJob = scope.launch {
            VolumeSessionBus.events.collect { event ->
                if (event is VolumeGestureEvent.KeyUp) {
                    val active = synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }
                    if (active) onVolumeHoldKeyReleased()
                    else markHoldKeyUpBeforeRecording()
                }
            }
        }
    }

    fun startVolumeHoldVoiceCapture() {
        if (!enableOverlayAutoSave || !volumeHoldVoiceRequested) return
        if (s().editorMode != ContentModeValues.NOTE) {
            _state.update { it.copy(errorMessage = "仅笔记模式支持按住说话") }
            return
        }
        val sv = voiceCapture ?: run {
            _state.update { it.copy(errorMessage = "语音识别无法使用") }
            return
        }
        if (!sv.isModelInstalled()) {
            _state.update { it.copy(errorMessage = "语音模型未安装") }
            return
        }
        if (volumeHoldCaptureActive()) return

        // Clear stale key-up-before-recording flag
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
            volumeHoldDraftPrefix = s().draft
            val pcm = File(voiceCapturesDir(), "hold_${System.currentTimeMillis()}.pcm")
            volumeHoldPcmTemp = pcm
            beginVoiceListeningState()
            _state.update { it.copy(errorMessage = null) }

            val started = sv.startContinuousRecording(
                pcmOutputFile = pcm,
                onPartialText = { display ->
                    _state.update { it.copy(draft = mergeHoldDisplay(volumeHoldDraftPrefix, display), errorMessage = null) }
                    scheduleOverlayAutoSave(); scheduleVolumeKeyIdleAutosave()
                },
                onError = {
                    synchronized(volumeHoldStartGate) { overlayVolumeHoldActive = false }
                    endVoiceListeningState(); cancelHoldPcmScratch()
                    _state.update { it.copy(errorMessage = "语音识别错误") }
                },
                onInputPcmSamples = { samples -> pushVoicePcmSamples(samples) },
                pcmPreviewSamples = VOICE_PCM_PREVIEW_POINTS,
                allowStartBeforeEngineReady = true,
            )
            if (!started) {
                engineLoadJob.cancel()
                synchronized(volumeHoldStartGate) { overlayVolumeHoldActive = false }
                endVoiceListeningState(); cancelHoldPcmScratch()
                _state.update { it.copy(errorMessage = "语音无法启动") }
            }
        }
    }

    fun onVolumeHoldKeyReleased() {
        if (!enableOverlayAutoSave || !volumeHoldVoiceRequested) return
        synchronized(volumeHoldStartGate) {
            if (!overlayVolumeHoldActive) return
            overlayVolumeHoldActive = false
        }
        voiceCapture?.stopRecording()
        endVoiceListeningState()
        val pcm = volumeHoldPcmTemp
        volumeHoldPcmTemp = null
        if (pcm == null || !pcm.isFile) return
        scope.launch(Dispatchers.Default) { finalizePcmToWav(pcm) }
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
        if (s().editorMode == ContentModeValues.TODO) {
            _state.update { st ->
                val rows = st.todoRows
                val newRows = when {
                    rows.isEmpty() -> listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, chunk, false))
                    rows.last().text.isBlank() -> rows.dropLast(1) + rows.last().copy(text = chunk)
                    else -> rows + FlashTodoEditorRow(allocClientTodoRowId(), null, chunk, false)
                }
                st.copy(todoRows = newRows, errorMessage = null)
            }
            syncDraftFromTodoRows()
            scheduleOverlayAutoSave(); scheduleVolumeKeyIdleAutosave()
            return
        }
        val p = s().draft.trimEnd()
        _state.update { it.copy(draft = if (p.isEmpty()) chunk else "$p $chunk", errorMessage = null) }
        scheduleOverlayAutoSave(); scheduleVolumeKeyIdleAutosave()
    }

    // ===== Waveform =====

    private fun beginVoiceListeningState() {
        resetVoiceWaveform()
        _state.update { it.copy(isVoiceRecording = true) }
    }
    private fun endVoiceListeningState() {
        resetVoiceWaveform()
        _state.update { it.copy(isVoiceRecording = false, audioLevel = 0f) }
    }
    private fun resetVoiceWaveform() {
        _state.update { it.copy(voiceWaveform = FloatArray(VOICE_WAVE_POINT_COUNT) { 0f }) }
        rmsSynthPhase = 0f
    }

    private fun pushVoicePcmSamples(samples: FloatArray) {
        if (!s().isVoiceRecording || samples.isEmpty()) return
        _state.update { st ->
            val prev = st.voiceWaveform
            if (prev.size != VOICE_WAVE_POINT_COUNT) return@update st.copy(voiceWaveform = FloatArray(VOICE_WAVE_POINT_COUNT) { 0f })
            val out = FloatArray(prev.size)
            val cc = samples.size.coerceAtMost(prev.size)
            val shift = prev.size - cc
            if (shift > 0) System.arraycopy(prev, cc, out, 0, shift)
            for (i in 0 until cc) out[shift + i] = samples[i].coerceIn(-1f, 1f)
            st.copy(voiceWaveform = out)
        }
    }

    private fun finalizeTapVoicePcmToWavAsync(pcm: File) {
        scope.launch(Dispatchers.Default) { finalizePcmToWav(pcm) }
    }

    private suspend fun finalizePcmToWav(pcm: File) {
        val wavPath = VoicePcmHelper.convertPcmFileToWavPath(pcm, 16_000) ?: return
        val id = activeNoteId ?: draftNoteIdCreatedThisSession
        if (id != null) capsuleRepository.updateVoiceRecordingPath(id, wavPath)
        else pendingVoiceWavPath = wavPath
        scheduleDecodeRecordingWaveform(wavPath)
    }

    private fun scheduleDecodeRecordingWaveform(path: String?) {
        if (path.isNullOrBlank()) {
            scope.launch(Dispatchers.Main.immediate) {
                _state.update { it.copy(
                    voiceRecordingPlaybackPath = null,
                    voiceRecordingFileWaveform = FloatArray(0),
                )}
            }
            return
        }
        scope.launch(Dispatchers.Default) {
            val pcm = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(path, VOICE_WAVE_POINT_COUNT)
            withContext(Dispatchers.Main.immediate) {
                _state.update { it.copy(
                    voiceRecordingPlaybackPath = path.takeIf { File(it).isFile },
                    voiceRecordingFileWaveform = pcm,
                )}
            }
        }
    }

    private fun voiceCapturesDir() = File(appContext.filesDir, "voice_captures").apply { mkdirs() }

    private fun stopVolumeHoldForReset() {
        val was = synchronized(volumeHoldStartGate) { val a = overlayVolumeHoldActive; overlayVolumeHoldActive = false; a }
        if (was) voiceCapture?.stopRecording()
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
        if (trimmedNonBlank(s().draft) == null) return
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
            _state.update { it.copy(noteMediaItems = emptyList(), pendingCapsuleTypeToConfirm = null) }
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
        voiceCapture?.stopRecording()
        endVoiceListeningState()
        voiceContributionInSession = false
        overlaySaveMutex.withLock {
            overlaySessionDiscarded = false
            activeNoteId = null; draftNoteIdCreatedThisSession = null
            lastOverlayCapsulesFingerprint = null
            _state.update {
                FlashNoteUiState()  // reset to defaults
            }
        }
        pendingVoiceWavPath = null
        scheduleDecodeRecordingWaveform(null)
    }

    private suspend fun persistOverlayDraft() {
        val mode = s().editorMode
        val ctype = CapsuleType.fromName(s().capsuleType)?.dbValue ?: CapsuleTypeValues.BLUE
        val inputMethod = resolveInputMethod()
        val id = activeNoteId

        if (mode == ContentModeValues.NOTE) { if (trimmedNonBlank(s().draft) == null) return }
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
                capsuleRepository.upsertDraft(id, s().draft, ctype, inputMethod, sourceLabel)
                    .onSuccess { nid ->
                        if (nid != null) {
                            markPersisted(nid, fp, ContentModeValues.NOTE)
                            attachPendingVoice(nid)
                            commitPendingMedia(nid)
                        }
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

    private suspend fun commitPendingMedia(capsuleId: String) {
        val pending = s().noteMediaItems.filter { !it.isPersisted }
        if (pending.isEmpty()) return
        val persisted = mutableSetOf<String>()
        for (item in pending) {
            capsuleRepository.appendMediaItems(
                capsuleId,
                listOf(MediaDraft(uri = item.uri, mimeType = item.mimeType, sizeBytes = item.sizeBytes)),
            ).onSuccess { persisted.add(item.uri) }
        }
        if (persisted.isEmpty()) return
        _state.update { st ->
            st.copy(noteMediaItems = st.noteMediaItems.map {
                if (it.uri in persisted) it.copy(isPersisted = true) else it
            })
        }
    }

    private fun buildFingerprint(): String {
        val st = s()
        val mode = st.editorMode
        val type = st.capsuleType
        return if (mode == ContentModeValues.TODO) {
            "mode=$mode;type=$type;rows=${st.todoRows.joinToString("|") { "${it.text.trim()}::${it.isDone}" }}"
        } else {
            "mode=$mode;type=$type;draft=${st.draft.trim()};media=${
                st.noteMediaItems.joinToString("|") { item ->
                    val t = item.tempRef?.takeIf { it.isNotBlank() } ?: item.id?.toString().orEmpty()
                    "${item.uri}#$t#${item.sortOrder}"
                }
            }"
        }
    }

    private fun todoLineDrafts() = s().todoRows
        .map { TodoLineDraft(text = it.text.trim(), isDone = it.isDone) }
        .filter { it.text.isNotEmpty() }

    private fun resolveInputMethod() =
        if (voiceContributionInSession) InputMethodValues.MIXED else InputMethodValues.MANUAL

    // ===== Test support =====

    /** @VisibleForTesting */
    internal fun setNoteMediaItemsForTest(items: List<FlashMediaEditorItem>) {
        _state.update { it.copy(noteMediaItems = items) }
    }

    // ===== Cleanup =====

    fun dispose() {
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        volumeHoldReleaseCollectJob?.cancel()
        volumeHoldReleaseCollectJob = null
        stopVolumeHoldForReset()
        voiceCapture?.stopRecording()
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
