package com.example.minddump.feature.flashnote.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.R
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.feature.capsule.data.EmptyCapsuleContentException
import com.example.minddump.feature.capsule.data.EmptyTodoItemsException
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.TodoLineDraft
import com.example.minddump.feature.capsule.data.ReminderRepository
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.ui.ReminderListUi
import com.example.minddump.feature.flashnote.data.EmptyNoteContentException
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.trimmedNonBlankContent
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import com.example.minddump.feature.flashnote.domain.toFlashNoteItem
import com.example.minddump.feature.quickinput.SherpaOfflineVoiceCapture
import com.example.minddump.feature.quickinput.VoiceRecognitionManager
import com.example.minddump.feature.quickinput.VoiceRecordingPcmToWav
import com.example.minddump.feature.quickinput.VoiceRecordingWaveformDecoder
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller
import com.example.minddump.settings.MAX_VOLUME_HOLD_AUTORECORD_ARM_MS
import com.example.minddump.trigger.data.VolumeHoldVoiceNotifier
import com.example.minddump.settings.DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.OptIn

class FlashNoteViewModel(
    application: Application,
    private val backend: QuickCaptureBackend,
    private val initialEditNoteId: Long?,
    newNoteDisplaySource: String?,
    private val enableOverlayAutoSave: Boolean = false,
    private val reminderRepository: ReminderRepository? = null,
    /** When non-null (instrumentation tests), overrides volume idle auto-save delay. */
    private val overlayVolumeIdleAutosaveMsForTests: Long? = null,
) : AndroidViewModel(application) {

    private val isCapsuleBackend: Boolean = backend is QuickCaptureBackend.Capsules

    private var overlayVolumeIdleAutosaveMs: Long =
        overlayVolumeIdleAutosaveMsForTests ?: DEFAULT_VOLUME_IDLE_AUTOSAVE_MS

    private val overlaySourceLabel: String? =
        if (enableOverlayAutoSave && initialEditNoteId == null) newNoteDisplaySource else null

    private val _displaySource = MutableStateFlow(
        if (initialEditNoteId != null) "" else (newNoteDisplaySource ?: ""),
    )
    val displaySource: StateFlow<String> = _displaySource.asStateFlow()

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    private val _todoRows = MutableStateFlow<List<FlashTodoEditorRow>>(emptyList())
    val todoRows: StateFlow<List<FlashTodoEditorRow>> = _todoRows.asStateFlow()

    private val _noteMediaItems = MutableStateFlow<List<FlashMediaEditorItem>>(emptyList())
    val noteMediaItems: StateFlow<List<FlashMediaEditorItem>> = _noteMediaItems.asStateFlow()

    private var nextClientTodoRowId = -1L
    private fun allocClientTodoRowId(): Long = nextClientTodoRowId--

    private val _selectedCapsuleType = MutableStateFlow(CapsuleTypeValues.BLUE)
    val selectedCapsuleType: StateFlow<String> = _selectedCapsuleType.asStateFlow()

    private val _editorMode = MutableStateFlow(ContentModeValues.NOTE)
    val editorMode: StateFlow<String> = _editorMode.asStateFlow()

    private val _markdownSurfaceMode = MutableStateFlow(FlashNoteMarkdownSurfaceMode.EDIT)
    val markdownSurfaceMode: StateFlow<FlashNoteMarkdownSurfaceMode> =
        _markdownSurfaceMode.asStateFlow()
    private val _loadedContentMode = MutableStateFlow(ContentModeValues.NOTE)
    private val _pendingCapsuleTypeToConfirm = MutableStateFlow<String?>(null)
    /** Eager sharing: dialog gating must not depend on UI having subscribed first (WhileSubscribed would keep [false] until a collector appears). */
    val requiresNoteToTodoMediaConfirm: StateFlow<Boolean> =
        combine(_pendingCapsuleTypeToConfirm, _noteMediaItems) { pending, media ->
            pending == CapsuleTypeValues.ORANGE && media.isNotEmpty()
        }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val requiresTodoToNoteConversionConfirm: StateFlow<Boolean> = combine(
        _editorMode,
        _loadedContentMode,
    ) { editorMode, loadedMode ->
        isCapsuleBackend &&
            initialEditNoteId != null &&
            loadedMode == ContentModeValues.TODO &&
            editorMode == ContentModeValues.NOTE
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private var voiceContributionInSession: Boolean = false
    private var voiceManager: VoiceRecognitionManager? = null
    private val sherpaVoice: SherpaOfflineVoiceCapture? =
        if (isCapsuleBackend && SherpaOnnxModelInstaller.isModelInstalled(application)) {
            SherpaOfflineVoiceCapture(application)
        } else {
            null
        }
    /** Activity (or other UI context) for [SpeechRecognizer] binding; falls back to application. */
    private var speechRecognizerHostContext: Context? = null

    fun setSpeechRecognizerHost(context: Context?) {
        speechRecognizerHostContext = context
    }

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val isEditMode: Boolean = initialEditNoteId != null

    private val _voiceWaveform = MutableStateFlow(voiceTraceBaseline())
    val voiceWaveform: StateFlow<FloatArray> = _voiceWaveform.asStateFlow()

    private fun voiceTraceBaseline(): FloatArray =
        FloatArray(VOICE_WAVE_POINT_COUNT) { 0f }

    private fun resetVoiceWaveform() {
        _voiceWaveform.value = voiceTraceBaseline()
        rmsSynthPhase = 0f
    }

    private fun pushVoicePcmSamples(samples: FloatArray) {
        if (!_isVoiceListening.value) return
        if (samples.isEmpty()) return
        _voiceWaveform.update { prev ->
            if (prev.size != VOICE_WAVE_POINT_COUNT) return@update voiceTraceBaseline()
            val out = FloatArray(prev.size)
            val copyCount = samples.size.coerceAtMost(prev.size)
            val shift = prev.size - copyCount
            if (shift > 0) {
                System.arraycopy(prev, copyCount, out, 0, shift)
            }
            for (i in 0 until copyCount) {
                out[shift + i] = samples[i].coerceIn(-1f, 1f)
            }
            out
        }
    }

    /**
     * System recognizer has no raw PCM callback; synthesize a small signed trace from RMS only.
     * Sherpa path uses true signed PCM via [pushVoicePcmSamples].
     */
    private fun pushVoiceInputLevel(level: Float) {
        if (!_isVoiceListening.value) return
        val v = level.coerceIn(0f, 1f)
        if (v <= 0f) return
        val samples = FloatArray(VOICE_RMS_SYNTH_POINTS)
        var phase = rmsSynthPhase
        val amp = (0.05f + 0.95f * v).coerceIn(0f, 1f)
        for (i in samples.indices) {
            phase += (0.22f + 0.58f * v)
            samples[i] = (kotlin.math.sin(phase.toDouble()).toFloat() * amp).coerceIn(-1f, 1f)
        }
        rmsSynthPhase = phase
        pushVoicePcmSamples(samples)
    }

    private fun pushVoiceInputLevelFromRmsDb(rmsDb: Float) {
        if (!_isVoiceListening.value) return
        // Engine-reported dB is device-dependent; bias slightly so quiet speech still moves the strip.
        val v = ((rmsDb + 4f) / 10f).coerceIn(0f, 1f)
        pushVoiceInputLevel(v)
    }

    private fun beginVoiceListeningState() {
        resetVoiceWaveform()
        _isVoiceListening.value = true
    }

    private fun endVoiceListeningState() {
        _isVoiceListening.value = false
        resetVoiceWaveform()
    }

    private val _voiceRecordingFileWaveform = MutableStateFlow(FloatArray(0))
    val voiceRecordingFileWaveform: StateFlow<FloatArray> =
        _voiceRecordingFileWaveform.asStateFlow()

    private val _voiceRecordingPlaybackPath = MutableStateFlow<String?>(null)
    val voiceRecordingPlaybackPath: StateFlow<String?> =
        _voiceRecordingPlaybackPath.asStateFlow()

    /** WAV ready for DB once a capsule row id exists (new note before first save). */
    private var pendingVoiceWavPath: String? = null
    private var rmsSynthPhase: Float = 0f

    private fun scheduleDecodeRecordingWaveform(path: String?) {
        if (path.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                _voiceRecordingPlaybackPath.value = null
                _voiceRecordingFileWaveform.value = FloatArray(0)
            }
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val pcm = VoiceRecordingWaveformDecoder.decodeWavToSignedPcmSamples(
                path,
                VOICE_WAVE_POINT_COUNT,
            )
            withContext(Dispatchers.Main.immediate) {
                _voiceRecordingPlaybackPath.value = path.takeIf { File(it).isFile }
                _voiceRecordingFileWaveform.value = pcm
            }
        }
    }

    private fun resolveVoiceAttachmentCapsuleId(): Long? =
        activeNoteId ?: draftNoteIdCreatedThisSession ?: navNewDraftId ?: initialEditNoteId

    private fun attachPendingVoiceToCapsule(capsuleId: Long) {
        val path = pendingVoiceWavPath ?: return
        val repo = (backend as? QuickCaptureBackend.Capsules)?.repository ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.updateVoiceRecordingPath(capsuleId, path).onSuccess {
                pendingVoiceWavPath = null
            }
        }
    }

    private fun voiceCapturesDir(): File =
        File(getApplication<Application>().filesDir, "voice_captures").apply { mkdirs() }

    private fun finalizeTapVoicePcmToWavAsync(pcm: File) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val len = pcm.length()
                if (len < 1600L) {
                    pcm.delete()
                    return@launch
                }
                val wav = File(pcm.parent, pcm.nameWithoutExtension + ".wav")
                val converted = VoiceRecordingPcmToWav.convertPcm16MonoToWav(pcm, wav, 16_000)
                if (converted.isFailure) {
                    pcm.delete()
                    return@launch
                }
                pcm.delete()
                val repo = (backend as? QuickCaptureBackend.Capsules)?.repository
                val id = resolveVoiceAttachmentCapsuleId()
                if (repo != null && id != null) {
                    withContext(Dispatchers.IO) {
                        repo.updateVoiceRecordingPath(id, wav.absolutePath)
                    }
                    pendingVoiceWavPath = null
                } else {
                    pendingVoiceWavPath = wav.absolutePath
                }
                scheduleDecodeRecordingWaveform(wav.absolutePath)
            } catch (_: Exception) {
                pcm.delete()
            }
        }
    }

    val reminders: StateFlow<List<ReminderListUi>> = run {
        val id = initialEditNoteId
        val repo = reminderRepository
        if (id != null && repo != null && isCapsuleBackend) {
            repo.observeByCapsule(id)
                .map { list ->
                    list.map { ReminderListUi(it.id, it.remindAtMillis, it.status) }
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        } else {
            MutableStateFlow<List<ReminderListUi>>(emptyList()).asStateFlow()
        }
    }

    private val _saveSucceeded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveSucceeded: SharedFlow<Unit> = _saveSucceeded.asSharedFlow()

    private val overlaySaveMutex = Mutex()
    private var overlayAutoSaveJob: Job? = null
    private var overlayVolumeIdleAutosaveJob: Job? = null
    private var navEditAutoSaveJob: Job? = null
    private val navEditSaveMutex = Mutex()
    private var lastNavEditFingerprint: String? = null
    private var navAutoSaveSourceKey: String? = null
    private var navNewDraftId: Long? = null
    private var navNewDraftContentMode: String? = null
    private var activeNoteId: Long? = null
    private var lastPersistedTrimmed: String? = null
    /** Capsule overlay: last DB content mode we successfully wrote for [activeNoteId]. */
    private var overlayDraftContentMode: String = ContentModeValues.NOTE
    /** Capsule overlay: skip writes only when mode, type, and body match last successful persist. */
    private var lastOverlayCapsulesFingerprint: String? = null
    private var draftNoteIdCreatedThisSession: Long? = null
    /** After explicit cancel: skip [flushOverlayDraftNow] so onStop does not re-insert the draft. */
    private var overlaySessionDiscarded: Boolean = false

    private var volumeHoldVoiceRequested: Boolean = false
    private var volumeHoldSessionId: Long = -1L
    private var overlayVolumeHoldActive: Boolean = false
    private var volumeHoldDraftPrefix: String = ""
    private var volumeHoldPcmTemp: File? = null
    private var volumeHoldReleaseCollectJob: Job? = null
    private var volumeHoldAutoRecordArmMs: Long = 0L
    private val volumeHoldKeyReleasedBeforeRecording = AtomicBoolean(false)
    private val volumeHoldStartGate = Any()
    private val _volumeHoldPureEditRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val volumeHoldPureEditRequests: SharedFlow<Unit> = _volumeHoldPureEditRequests.asSharedFlow()

    private val _volumeHoldParams = MutableStateFlow(false to -1L)
    val volumeHoldParams: StateFlow<Pair<Boolean, Long>> = _volumeHoldParams.asStateFlow()

    init {
        val id = initialEditNoteId
        if (id != null) {
            viewModelScope.launch {
                when (backend) {
                    is QuickCaptureBackend.FlashNotes -> {
                        val item = backend.repository.getById(id) ?: return@launch
                        _draft.value = item.content
                        _displaySource.value = item.source
                    }
                    is QuickCaptureBackend.Capsules -> {
                        val capsule = backend.repository.getById(id) ?: return@launch
                        applyLoadedCapsule(capsule)
                    }
                }
            }
        }
        val offlineCapture = sherpaVoice
        if (offlineCapture != null) {
            viewModelScope.launch(Dispatchers.Default) {
                offlineCapture.ensureEngineLoaded()
            }
        }
    }

    private suspend fun applyLoadedCapsule(capsule: FlashCapsule) {
        _pendingCapsuleTypeToConfirm.value = null
        _draft.value = capsule.content
        _displaySource.value = capsule.source
        _selectedCapsuleType.value = capsule.capsuleType
        _loadedContentMode.value = capsule.contentMode
        _editorMode.value = capsule.contentMode
        if (capsule.contentMode == ContentModeValues.TODO) {
            _markdownSurfaceMode.value = FlashNoteMarkdownSurfaceMode.EDIT
            _noteMediaItems.value = emptyList()
            val todos = (backend as? QuickCaptureBackend.Capsules)
                ?.repository
                ?.listTodoItemsSync(capsule.id)
                .orEmpty()
            if (todos.isNotEmpty()) {
                _todoRows.value = todos.map {
                    FlashTodoEditorRow(
                        rowId = it.id,
                        serverItemId = it.id,
                        text = it.content,
                        isDone = it.isDone,
                    )
                }
                _draft.value = todos.joinToString("\n") { it.content }
            } else {
                _todoRows.value =
                    listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, "", false))
                syncDraftFromTodoRows()
            }
        } else {
            _todoRows.value = emptyList()
            val mediaItems = (backend as? QuickCaptureBackend.Capsules)
                ?.repository
                ?.listMediaItemsSync(capsule.id)
                .orEmpty()
            _noteMediaItems.value = mediaItems.mapIndexed { index, media ->
                FlashMediaEditorItem(
                    id = media.id,
                    tempRef = null,
                    uri = media.uri,
                    mimeType = media.mimeType,
                    sortOrder = index,
                    isPersisted = true,
                    altText = "图片${index + 1}",
                    width = media.width,
                    height = media.height,
                    sizeBytes = media.sizeBytes,
                )
            }
        }
        scheduleDecodeRecordingWaveform(capsule.voiceRecordingPath)
    }

    fun onSelectedCapsuleTypeChange(type: String) {
        if (!isCapsuleBackend) return
        if (!isKnownCapsuleTypeForUi(type)) return
        if (type == CapsuleTypeValues.ORANGE && _editorMode.value == ContentModeValues.NOTE) {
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
        val pending = _pendingCapsuleTypeToConfirm.value ?: return
        if (pending != CapsuleTypeValues.ORANGE) return
        _pendingCapsuleTypeToConfirm.value = null
        _noteMediaItems.value = emptyList()
        _draft.value = MarkdownMediaAdapter.clearAllReferences(_draft.value)
        applyCapsuleTypeChange(pending)
    }

    fun dismissSwitchNoteToTodoConfirm() {
        _pendingCapsuleTypeToConfirm.value = null
    }

    private fun applyCapsuleTypeChange(type: String) {
        val previous = _selectedCapsuleType.value
        val previousMode = _editorMode.value
        if (previous == CapsuleTypeValues.ORANGE && type != CapsuleTypeValues.ORANGE) {
            val fromTodos = _todoRows.value.joinToString("\n") { it.text }.trimEnd()
            if (fromTodos.isNotEmpty()) {
                _draft.value = fromTodos
            }
            _todoRows.value = emptyList()
        }
        _selectedCapsuleType.value = type
        _editorMode.value =
            if (type == CapsuleTypeValues.ORANGE) ContentModeValues.TODO else ContentModeValues.NOTE
        if (_editorMode.value == ContentModeValues.TODO) {
            _markdownSurfaceMode.value = FlashNoteMarkdownSurfaceMode.EDIT
        }
        val modeChanged = previousMode != _editorMode.value
        _errorMessage.value = null
        if (type == CapsuleTypeValues.ORANGE && previous != CapsuleTypeValues.ORANGE) {
            ensureTodoRowsFromDraftOrBlank()
        }
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded(immediate = modeChanged)
    }

    fun configureNavAutoSaveSource(sourceKey: String?) {
        navAutoSaveSourceKey = sourceKey
    }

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
        volumeHoldReleaseCollectJob = viewModelScope.launch {
            if (VolumeHoldVoiceNotifier.consumeKeyUpIfMatches(volumeHoldSessionId)) {
                val activeNow = synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }
                if (activeNow) {
                    onVolumeHoldKeyReleased()
                } else {
                    markVolumeHoldKeyReleasedWhileNotRecording()
                }
            }
            VolumeHoldVoiceNotifier.volumeKeyReleased.collect { releasedSid ->
                if (releasedSid == volumeHoldSessionId) {
                    val activeNow = synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }
                    if (activeNow) {
                        onVolumeHoldKeyReleased()
                    } else {
                        markVolumeHoldKeyReleasedWhileNotRecording()
                    }
                }
            }
        }
    }

    private fun markVolumeHoldKeyReleasedWhileNotRecording() {
        val shouldSignalPureEdit = synchronized(volumeHoldStartGate) {
            if (!overlayVolumeHoldActive) {
                volumeHoldKeyReleasedBeforeRecording.set(true)
                true
            } else {
                false
            }
        }
        if (shouldSignalPureEdit) {
            _volumeHoldPureEditRequests.tryEmit(Unit)
        }
    }

    private suspend fun abortVolumeHoldIfKeyReleasedPending(): Boolean {
        val released = synchronized(volumeHoldStartGate) {
            volumeHoldKeyReleasedBeforeRecording.getAndSet(false)
        }
        if (released) {
            _volumeHoldPureEditRequests.tryEmit(Unit)
            return true
        }
        return false
    }

    private fun volumeHoldCaptureAlreadyActive(): Boolean =
        synchronized(volumeHoldStartGate) { overlayVolumeHoldActive }

    fun startVolumeHoldVoiceCapture() {
        if (!enableOverlayAutoSave || !volumeHoldVoiceRequested) return
        if (_editorMode.value != ContentModeValues.NOTE) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.volume_hold_note_mode_only)
            return
        }
        val sv = sherpaVoice ?: return
        if (!sv.isModelInstalled()) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.volume_hold_offline_required)
            return
        }
        if (volumeHoldCaptureAlreadyActive()) return
        viewModelScope.launch {
            if (abortVolumeHoldIfKeyReleasedPending()) return@launch
            val arm = volumeHoldAutoRecordArmMs
            if (arm > 0L) {
                delay(arm)
                if (abortVolumeHoldIfKeyReleasedPending()) return@launch
            }
            // Load Sherpa in parallel with mic capture so hold-to-talk does not wait on model init.
            val engineLoadJob = viewModelScope.launch(Dispatchers.Default) {
                sv.ensureEngineLoaded()
            }
            if (abortVolumeHoldIfKeyReleasedPending()) {
                engineLoadJob.cancel()
                return@launch
            }
            val committed = synchronized(volumeHoldStartGate) {
                if (volumeHoldKeyReleasedBeforeRecording.getAndSet(false)) {
                    false
                } else {
                    overlayVolumeHoldActive = true
                    true
                }
            }
            if (!committed) {
                _volumeHoldPureEditRequests.tryEmit(Unit)
                return@launch
            }
            voiceContributionInSession = true
            volumeHoldDraftPrefix = _draft.value
            val dir = File(getApplication<Application>().filesDir, "voice_captures").apply { mkdirs() }
            val pcm = File(dir, "hold_${System.currentTimeMillis()}.pcm")
            volumeHoldPcmTemp = pcm
            beginVoiceListeningState()
            _errorMessage.value = null
            val started = sv.startContinuousRecording(
                pcmOutputFile = pcm,
                onPartialText = { display ->
                    _draft.value = mergeVolumeHoldDisplay(volumeHoldDraftPrefix, display)
                    _errorMessage.value = null
                    if (overlaySourceLabel != null) {
                        scheduleOverlayDebouncedSave()
                        scheduleVolumeKeyIdleAutosaveIfNeeded()
                    }
                },
                onError = {
                    synchronized(volumeHoldStartGate) {
                        overlayVolumeHoldActive = false
                    }
                    endVoiceListeningState()
                    cancelVolumeHoldPcmScratchFile()
                    _errorMessage.value =
                        getApplication<Application>().getString(R.string.capsule_voice_error)
                },
                onInputLevel = null,
                onInputPcmSamples = { samples -> pushVoicePcmSamples(samples) },
                pcmPreviewSamples = VOICE_PCM_PREVIEW_POINTS,
                allowStartBeforeEngineReady = true,
            )
            if (!started) {
                engineLoadJob.cancel()
                synchronized(volumeHoldStartGate) {
                    overlayVolumeHoldActive = false
                }
                endVoiceListeningState()
                cancelVolumeHoldPcmScratchFile()
                _errorMessage.value =
                    getApplication<Application>().getString(R.string.capsule_voice_unavailable)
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
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val len = pcm.length()
                if (len < 1600L) {
                    pcm.delete()
                    return@launch
                }
                val wav = File(pcm.parent, pcm.nameWithoutExtension + ".wav")
                val converted = VoiceRecordingPcmToWav.convertPcm16MonoToWav(pcm, wav, 16_000)
                if (converted.isFailure) {
                    pcm.delete()
                    return@launch
                }
                pcm.delete()
                val repo = (backend as? QuickCaptureBackend.Capsules)?.repository
                val id = activeNoteId ?: draftNoteIdCreatedThisSession
                if (repo != null && id != null) {
                    withContext(Dispatchers.IO) {
                        repo.updateVoiceRecordingPath(id, wav.absolutePath)
                    }
                } else {
                    pendingVoiceWavPath = wav.absolutePath
                }
                scheduleDecodeRecordingWaveform(wav.absolutePath)
            } catch (_: Exception) {
                pcm.delete()
            }
        }
    }

    private fun mergeVolumeHoldDisplay(prefix: String, transcript: String): String {
        val t = transcript.trim()
        if (t.isEmpty()) return prefix
        val p = prefix.trimEnd()
        return if (p.isEmpty()) t else "$p $t"
    }

    private fun cancelVolumeHoldPcmScratchFile() {
        volumeHoldPcmTemp?.delete()
        volumeHoldPcmTemp = null
    }

    private fun stopVolumeHoldVoiceForSessionReset() {
        val wasActive = synchronized(volumeHoldStartGate) {
            val a = overlayVolumeHoldActive
            if (a) overlayVolumeHoldActive = false
            a
        }
        if (wasActive) {
            sherpaVoice?.stopRecording()
            endVoiceListeningState()
        }
        cancelVolumeHoldPcmScratchFile()
    }

    fun onVoiceToggle() {
        if (!isCapsuleBackend) return
        if (_isVoiceListening.value) {
            if (volumeHoldCaptureAlreadyActive()) {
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
            viewModelScope.launch {
                if (!sv.ensureEngineLoaded()) {
                    startSystemVoiceRecognizerForToggle()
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
                        _errorMessage.value =
                            getApplication<Application>().getString(R.string.capsule_voice_error)
                    },
                    onInputLevel = null,
                    onInputPcmSamples = { samples -> pushVoicePcmSamples(samples) },
                    pcmPreviewSamples = VOICE_PCM_PREVIEW_POINTS,
                    pcmOutputFile = pcmTap,
                )
                if (started) {
                    beginVoiceListeningState()
                } else {
                    pcmTap.delete()
                    startSystemVoiceRecognizerForToggle()
                }
            }
            return
        }
        startSystemVoiceRecognizerForToggle()
    }

    private fun startSystemVoiceRecognizerForToggle() {
        val manager = ensureVoiceManager() ?: return
        if (!manager.isAvailable()) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.capsule_voice_unavailable)
            return
        }
        val host = speechRecognizerHostContext ?: getApplication<Application>()
        if (!manager.startListening(host)) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.capsule_voice_unavailable)
            return
        }
        beginVoiceListeningState()
    }

    private fun ensureVoiceManager(): VoiceRecognitionManager? {
        if (!isCapsuleBackend) return null
        if (voiceManager != null) return voiceManager
        voiceManager = VoiceRecognitionManager(
            context = getApplication(),
            onPartialText = { },
            onFinalText = { text ->
                appendVoiceFinal(text)
                voiceManager?.stopListening()
                endVoiceListeningState()
            },
            onError = {
                voiceManager?.stopListening()
                endVoiceListeningState()
                _errorMessage.value =
                    getApplication<Application>().getString(R.string.capsule_voice_error)
            },
            onRmsDecibel = { db -> pushVoiceInputLevelFromRmsDb(db) },
        )
        return voiceManager
    }

    private fun appendVoiceFinal(text: String) {
        val chunk = text.trim()
        if (chunk.isEmpty()) return
        voiceContributionInSession = true
        if (_editorMode.value == ContentModeValues.TODO) {
            _todoRows.update { rows ->
                when {
                    rows.isEmpty() ->
                        listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, chunk, false))
                    rows.last().text.isBlank() -> {
                        val last = rows.last()
                        rows.dropLast(1) + last.copy(text = chunk)
                    }
                    else -> rows + FlashTodoEditorRow(allocClientTodoRowId(), null, chunk, false)
                }
            }
            syncDraftFromTodoRows()
            _errorMessage.value = null
            if (overlaySourceLabel != null) {
                scheduleOverlayDebouncedSave()
                scheduleVolumeKeyIdleAutosaveIfNeeded()
            }
            return
        }
        val prefix = _draft.value.trimEnd()
        val sep = if (prefix.isEmpty()) "" else " "
        _draft.value = prefix + sep + chunk
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onTodoRowTextChange(rowId: Long, text: String) {
        if (!isCapsuleBackend) return
        _todoRows.update { list -> list.map { if (it.rowId == rowId) it.copy(text = text) else it } }
        syncDraftFromTodoRows()
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onTodoRowToggle(rowId: Long) {
        if (!isCapsuleBackend) return
        val row = _todoRows.value.find { it.rowId == rowId } ?: return
        if (row.text.isBlank()) return
        val newDone = !row.isDone
        // Keep checklist status local until explicit save so Cancel can fully discard edits.
        _todoRows.update { list ->
            list.map { if (it.rowId == rowId) it.copy(isDone = newDone) else it }
        }
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onAddTodoRow() {
        if (!isCapsuleBackend) return
        _todoRows.update {
            it + FlashTodoEditorRow(allocClientTodoRowId(), null, "", false)
        }
        syncDraftFromTodoRows()
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onMarkdownSurfaceModeChange(mode: FlashNoteMarkdownSurfaceMode) {
        _markdownSurfaceMode.value = mode
    }

    fun onDraftChange(text: String) {
        if (isCapsuleBackend && _editorMode.value == ContentModeValues.TODO) return
        _draft.value = text
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onAddPickedMedia(uris: List<Uri>) {
        if (!isCapsuleBackend) return
        if (_editorMode.value == ContentModeValues.TODO) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.flash_note_media_not_supported_for_todo)
            return
        }
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        val existing = _noteMediaItems.value
        val additions = uris.mapIndexed { index, uri ->
            runCatching {
                resolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val nextOrder = existing.size + index
            val altText = "图片${nextOrder + 1}"
            FlashMediaEditorItem(
                id = null,
                tempRef = "temp-${UUID.randomUUID()}",
                uri = uri.toString(),
                mimeType = resolver.getType(uri) ?: "image/*",
                sortOrder = nextOrder,
                isPersisted = false,
                altText = altText,
            )
        }
        _noteMediaItems.value = (existing + additions).mapIndexed { idx, item ->
            item.copy(sortOrder = idx)
        }
        additions.forEach { item ->
            val token = item.tempRef ?: return@forEach
            insertMarkdownMediaReference(token, item.altText)
        }
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onRemoveMedia(item: FlashMediaEditorItem) {
        if (!isCapsuleBackend) return
        val token = item.id?.toString() ?: item.tempRef ?: return
        _noteMediaItems.value = _noteMediaItems.value
            .filterNot { it.id == item.id && it.tempRef == item.tempRef && it.uri == item.uri }
            .mapIndexed { index, media -> media.copy(sortOrder = index) }
        removeMarkdownMediaReference(token)
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    fun onMoveMediaUp(item: FlashMediaEditorItem) {
        reorderMediaByOffset(item, offset = -1)
    }

    fun onMoveMediaDown(item: FlashMediaEditorItem) {
        reorderMediaByOffset(item, offset = 1)
    }

    private fun insertMarkdownMediaReference(token: String, altText: String) {
        _draft.value = MarkdownMediaAdapter.appendReference(
            markdown = _draft.value,
            token = token,
            altText = altText,
        )
    }

    private fun reorderMediaByOffset(item: FlashMediaEditorItem, offset: Int) {
        if (!isCapsuleBackend) return
        val current = _noteMediaItems.value.toMutableList()
        val fromIndex = current.indexOfFirst {
            it.id == item.id && it.tempRef == item.tempRef && it.uri == item.uri
        }
        if (fromIndex < 0) return
        val target = (fromIndex + offset).coerceIn(0, current.lastIndex)
        if (target == fromIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(target, moved)
        val reordered = current.mapIndexed { index, media -> media.copy(sortOrder = index) }
        _noteMediaItems.value = reordered
        val orderedTokens = reordered.mapNotNull { mediaToken(it) }
        _draft.value = MarkdownMediaAdapter.rebuildReferencesInOrder(
            markdown = _draft.value,
            orderedTokens = orderedTokens,
        )
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
        scheduleNavEditAutoSaveIfNeeded()
    }

    private fun removeMarkdownMediaReference(token: String) {
        _draft.value = MarkdownMediaAdapter.removeReferencesByToken(
            markdown = _draft.value,
            token = token,
        )
    }

    private fun mediaToken(item: FlashMediaEditorItem): String? =
        item.id?.toString() ?: item.tempRef?.takeIf { it.isNotBlank() }

    private fun syncDraftFromTodoRows() {
        _draft.value = _todoRows.value.joinToString("\n") { it.text }
    }

    private fun parseDraftTodoLines(raw: String): List<String> =
        raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

    private fun ensureTodoRowsFromDraftOrBlank() {
        if (_todoRows.value.isNotEmpty()) return
        val parsed = parseDraftTodoLines(_draft.value)
        _todoRows.value = if (parsed.isEmpty()) {
            listOf(FlashTodoEditorRow(allocClientTodoRowId(), null, "", false))
        } else {
            parsed.map { FlashTodoEditorRow(allocClientTodoRowId(), null, it, false) }
        }
        syncDraftFromTodoRows()
    }

    private fun todoLineDraftsFromRows(): List<TodoLineDraft> =
        _todoRows.value
            .map { TodoLineDraft(text = it.text.trim(), isDone = it.isDone) }
            .filter { it.text.isNotEmpty() }

    private fun mediaDraftsFromState(): List<MediaDraft> =
        _noteMediaItems.value.mapIndexed { index, item ->
            MediaDraft(
                id = if (item.isPersisted) item.id else null,
                tempRef = item.tempRef,
                uri = item.uri,
                mimeType = item.mimeType,
                width = item.width,
                height = item.height,
                sizeBytes = item.sizeBytes,
                sortOrder = index,
            )
        }

    private fun scheduleOverlayDebouncedSave() {
        val label = overlaySourceLabel ?: return
        overlayAutoSaveJob?.cancel()
        overlayAutoSaveJob = viewModelScope.launch {
            delay(OVERLAY_AUTOSAVE_DEBOUNCE_MS)
            overlaySaveMutex.withLock {
                persistOverlayDraftLocked(label).onFailure { e ->
                    Log.w(TAG, "overlay auto-save failed", e)
                    _errorMessage.value = messageForSaveFailure(e)
                }
            }
        }
    }

    private fun scheduleNavEditAutoSaveIfNeeded(immediate: Boolean = false) {
        if (enableOverlayAutoSave) return
        val id = initialEditNoteId
        val sourceKey = navAutoSaveSourceKey
        if (id == null && sourceKey == null) return
        navEditAutoSaveJob?.cancel()
        navEditAutoSaveJob = viewModelScope.launch {
            if (!immediate) {
                delay(NAV_EDIT_AUTOSAVE_DEBOUNCE_MS)
            }
            navEditSaveMutex.withLock {
                persistNavAutoSaveLocked(id, sourceKey).onFailure { e ->
                    Log.w(TAG, "nav edit auto-save failed", e)
                    _errorMessage.value = messageForSaveFailure(e)
                }
            }
        }
    }

    /** Called when leaving edit route to avoid losing last keystrokes during debounce window. */
    fun flushNavEditAutosaveNow() {
        if (enableOverlayAutoSave) return
        val id = initialEditNoteId
        val sourceKey = navAutoSaveSourceKey
        if (id == null && sourceKey == null) return
        navEditAutoSaveJob?.cancel()
        viewModelScope.launch {
            navEditSaveMutex.withLock {
                persistNavAutoSaveLocked(id, sourceKey).onFailure { e ->
                    Log.w(TAG, "nav edit flush failed", e)
                    _errorMessage.value = messageForSaveFailure(e)
                }
            }
        }
    }

    private suspend fun persistNavAutoSaveLocked(
        editId: Long?,
        sourceKey: String?,
    ): Result<Unit> {
        val fingerprint = buildNavEditFingerprint()
        if (fingerprint == lastNavEditFingerprint) {
            return Result.success(Unit)
        }
        val result = if (editId != null) {
            persistNavExistingEditLocked(editId)
        } else {
            persistNavNewQuickDraftLocked(sourceKey)
        }
        result.onSuccess {
            lastNavEditFingerprint = fingerprint
            if (editId != null && _loadedContentMode.value != _editorMode.value) {
                _loadedContentMode.value = _editorMode.value
            }
        }
        return result
    }

    private suspend fun persistNavExistingEditLocked(editId: Long): Result<Unit> =
        when (backend) {
            is QuickCaptureBackend.FlashNotes ->
                backend.repository.updateExisting(editId, _draft.value)
            is QuickCaptureBackend.Capsules -> {
                val editorMode = _editorMode.value
                val loadedMode = _loadedContentMode.value
                when {
                    loadedMode == ContentModeValues.TODO &&
                        editorMode == ContentModeValues.NOTE ->
                        backend.repository.updateExistingNoteWithMedia(
                            editId,
                            _draft.value,
                            _selectedCapsuleType.value,
                            mediaDraftsFromState(),
                        )
                    editorMode == ContentModeValues.TODO ->
                        backend.repository.replaceTodoItems(
                            editId,
                            todoLineDraftsFromRows(),
                            _selectedCapsuleType.value,
                        )
                    else ->
                        backend.repository.updateExistingNoteWithMedia(
                            editId,
                            _draft.value,
                            _selectedCapsuleType.value,
                            mediaDraftsFromState(),
                        )
                }
            }
        }

    private suspend fun persistNavNewQuickDraftLocked(sourceKey: String?): Result<Unit> {
        val navSource = sourceKey ?: return Result.success(Unit)
        val persistedSource = FlashNoteRepository.navSourceToPersistedSource(navSource)
        return when (backend) {
            is QuickCaptureBackend.FlashNotes ->
                backend.repository
                    .upsertDraft(navNewDraftId, _draft.value, persistedSource)
                    .map { newId ->
                        if (newId != null) navNewDraftId = newId
                        Unit
                    }
            is QuickCaptureBackend.Capsules -> {
                val editorMode = _editorMode.value
                val todoLines = todoLineDraftsFromRows()
                if (editorMode == ContentModeValues.TODO) {
                    if (todoLines.isEmpty()) return Result.success(Unit)
                    val id = navNewDraftId
                    if (id == null) {
                        backend.repository.insertTodoCapsule(
                            lines = todoLines,
                            capsuleType = _selectedCapsuleType.value,
                            inputMethod = resolveNavInputMethod(),
                            source = persistedSource,
                        ).map {
                            navNewDraftId = it
                            navNewDraftContentMode = ContentModeValues.TODO
                            attachPendingVoiceToCapsule(it)
                            Unit
                        }
                    } else {
                        backend.repository.replaceTodoItems(
                            id,
                            todoLines,
                            _selectedCapsuleType.value,
                        ).map {
                            navNewDraftContentMode = ContentModeValues.TODO
                            Unit
                        }
                    }
                } else {
                    if (trimmedNonBlankContent(_draft.value) == null) return Result.success(Unit)
                    val id = navNewDraftId
                    if (id == null || navNewDraftContentMode == ContentModeValues.TODO) {
                        backend.repository.upsertNoteWithMedia(
                            id = id,
                            rawContent = _draft.value,
                            capsuleType = _selectedCapsuleType.value,
                            inputMethod = resolveNavInputMethod(),
                            source = persistedSource,
                            items = mediaDraftsFromState(),
                        ).map {
                            navNewDraftId = it
                            navNewDraftContentMode = ContentModeValues.NOTE
                            attachPendingVoiceToCapsule(it)
                            Unit
                        }
                    } else {
                        backend.repository.updateExistingNoteWithMedia(
                            id,
                            _draft.value,
                            _selectedCapsuleType.value,
                            mediaDraftsFromState(),
                        ).map {
                            navNewDraftContentMode = ContentModeValues.NOTE
                            Unit
                        }
                    }
                }
            }
        }
    }

    private fun buildNavEditFingerprint(): String {
        val mode = _editorMode.value
        val type = _selectedCapsuleType.value
        return if (mode == ContentModeValues.TODO) {
            val rowsFingerprint = _todoRows.value.joinToString(separator = "|") { row ->
                "${row.text.trim()}::${row.isDone}"
            }
            "mode=$mode;type=$type;rows=$rowsFingerprint"
        } else {
            val mediaFingerprint = _noteMediaItems.value.joinToString(separator = "|") { item ->
                val token = item.id?.toString() ?: item.tempRef.orEmpty()
                "${item.uri}#$token#${item.sortOrder}"
            }
            "mode=$mode;type=$type;draft=${_draft.value.trim()};media=$mediaFingerprint"
        }
    }

    /**
     * Volume-key quick capture only: persist draft if the user stops editing for
     * [overlayVolumeIdleAutosaveMs] (default 3 minutes) without tapping save.
     * Resets on each edit; does not block the next trigger (new activity / new ViewModel).
     */
    private fun scheduleVolumeKeyIdleAutosaveIfNeeded() {
        val label = overlaySourceLabel ?: return
        overlayVolumeIdleAutosaveJob?.cancel()
        overlayVolumeIdleAutosaveJob = null
        if (label != TRIGGER_SOURCE_VOLUME_KEY) return
        if (trimmedNonBlankContent(_draft.value) == null) return
        val delayMs = overlayVolumeIdleAutosaveMs
        if (delayMs <= 0L) return
        overlayVolumeIdleAutosaveJob = viewModelScope.launch {
            delay(delayMs)
            overlaySaveMutex.withLock {
                persistOverlayDraftLocked(label).onFailure { e ->
                    Log.w(TAG, "overlay volume idle auto-save failed", e)
                    _errorMessage.value = messageForSaveFailure(e)
                }
            }
        }
    }

    suspend fun flushOverlayDraftNow(overlaySourceLabel: String) {
        if (!enableOverlayAutoSave) return
        if (overlaySessionDiscarded) return
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        overlaySaveMutex.withLock {
            persistOverlayDraftLocked(overlaySourceLabel).onFailure { e ->
                Log.w(TAG, "overlay flush failed", e)
                _errorMessage.value = messageForSaveFailure(e)
            }
        }
        scheduleVolumeKeyIdleAutosaveIfNeeded()
    }

    suspend fun discardOverlaySessionIfNeeded() {
        if (!enableOverlayAutoSave) return
        overlaySessionDiscarded = true
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        overlaySaveMutex.withLock {
            val id = draftNoteIdCreatedThisSession ?: return@withLock
            when (backend) {
                is QuickCaptureBackend.FlashNotes -> backend.repository.deleteById(id)
                is QuickCaptureBackend.Capsules -> backend.repository.deleteHardById(id)
            }
            activeNoteId = null
            draftNoteIdCreatedThisSession = null
            lastPersistedTrimmed = null
            lastOverlayCapsulesFingerprint = null
            overlayDraftContentMode = ContentModeValues.NOTE
            _pendingCapsuleTypeToConfirm.value = null
            _noteMediaItems.value = emptyList()
        }
    }

    /**
     * [android.app.Activity.onNewIntent] path: same overlay Activity instance is reused
     * (e.g. SINGLE_TOP); clear in-memory draft and session ids so each trigger starts empty.
     */
    suspend fun resetOverlaySessionForNewTrigger() {
        if (!enableOverlayAutoSave) return
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        volumeHoldReleaseCollectJob?.cancel()
        volumeHoldReleaseCollectJob = null
        volumeHoldKeyReleasedBeforeRecording.set(false)
        stopVolumeHoldVoiceForSessionReset()
        sherpaVoice?.stopRecording()
        voiceManager?.stopListening()
        endVoiceListeningState()
        voiceContributionInSession = false
        overlaySaveMutex.withLock {
            overlaySessionDiscarded = false
            activeNoteId = null
            draftNoteIdCreatedThisSession = null
            lastPersistedTrimmed = null
            lastOverlayCapsulesFingerprint = null
            overlayDraftContentMode = ContentModeValues.NOTE
            overlayVolumeIdleAutosaveMs =
                overlayVolumeIdleAutosaveMsForTests ?: DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
            _draft.value = ""
            _todoRows.value = emptyList()
            _noteMediaItems.value = emptyList()
            _errorMessage.value = null
            _selectedCapsuleType.value = CapsuleTypeValues.BLUE
            _editorMode.value = ContentModeValues.NOTE
            _loadedContentMode.value = ContentModeValues.NOTE
            _pendingCapsuleTypeToConfirm.value = null
            _markdownSurfaceMode.value = FlashNoteMarkdownSurfaceMode.EDIT
        }
        pendingVoiceWavPath = null
        scheduleDecodeRecordingWaveform(null)
    }

    private suspend fun persistOverlayDraftLocked(overlaySourceLabel: String): Result<Long?> {
        val source = FlashNoteRepository.overlaySourceLabelToPersistedSource(overlaySourceLabel)
        return when (backend) {
            is QuickCaptureBackend.FlashNotes -> {
                val trimmed = trimmedNonBlankContent(_draft.value)
                if (trimmed == null) {
                    return Result.success(activeNoteId)
                }
                if (trimmed == lastPersistedTrimmed && activeNoteId != null) {
                    return Result.success(activeNoteId)
                }
                backend.repository.upsertDraft(activeNoteId, _draft.value, source).also { result ->
                    captureActiveIdFromUpsert(result, trimmed)
                }
            }
            is QuickCaptureBackend.Capsules ->
                persistOverlayCapsuleDraftLocked(source)
        }
    }

    private suspend fun persistOverlayCapsuleDraftLocked(source: String): Result<Long?> {
        val repo = (backend as QuickCaptureBackend.Capsules).repository
        val editorMode = _editorMode.value
        val capsuleType = _selectedCapsuleType.value
        val inputMethod = resolveOverlayInputMethod()
        val id = activeNoteId

        if (editorMode == ContentModeValues.NOTE) {
            if (trimmedNonBlankContent(_draft.value) == null) {
                return Result.success(id)
            }
        } else if (todoLineDraftsFromRows().isEmpty()) {
            return Result.success(id)
        }

        val fingerprint = buildNavEditFingerprint()
        if (fingerprint == lastOverlayCapsulesFingerprint && id != null) {
            return Result.success(id)
        }

        return when (editorMode) {
            ContentModeValues.TODO -> {
                val lines = todoLineDraftsFromRows()
                when {
                    id == null ->
                        repo.insertTodoCapsule(
                            lines = lines,
                            capsuleType = capsuleType,
                            inputMethod = inputMethod,
                            source = source,
                        ).fold(
                            onSuccess = { newId ->
                                markOverlayCapsuleDraftPersisted(newId, fingerprint, ContentModeValues.TODO)
                                Result.success(newId)
                            },
                            onFailure = { Result.failure(it) },
                        )
                    else ->
                        repo.replaceTodoItems(id, lines, capsuleType).fold(
                            onSuccess = {
                                markOverlayCapsuleDraftPersisted(id, fingerprint, ContentModeValues.TODO)
                                Result.success(id)
                            },
                            onFailure = { Result.failure(it) },
                        )
                }
            }
            ContentModeValues.NOTE -> {
                when {
                    id == null ->
                        repo.upsertNoteWithMedia(
                            id = null,
                            rawContent = _draft.value,
                            capsuleType = capsuleType,
                            inputMethod = inputMethod,
                            source = source,
                            items = mediaDraftsFromState(),
                        ).fold(
                            onSuccess = { newId ->
                                markOverlayCapsuleDraftPersisted(
                                    newId,
                                    fingerprint,
                                    ContentModeValues.NOTE,
                                )
                                Result.success(newId)
                            },
                            onFailure = { Result.failure(it) },
                        )
                    overlayDraftContentMode == ContentModeValues.TODO ->
                        repo.upsertNoteWithMedia(
                            id = id,
                            rawContent = _draft.value,
                            capsuleType = capsuleType,
                            inputMethod = inputMethod,
                            source = source,
                            items = mediaDraftsFromState(),
                        ).fold(
                            onSuccess = {
                                markOverlayCapsuleDraftPersisted(id, fingerprint, ContentModeValues.NOTE)
                                Result.success(id)
                            },
                            onFailure = { Result.failure(it) },
                        )
                    else ->
                        repo.upsertNoteWithMedia(
                            id = id,
                            rawContent = _draft.value,
                            capsuleType = capsuleType,
                            inputMethod = inputMethod,
                            source = source,
                            items = mediaDraftsFromState(),
                        ).fold(
                            onSuccess = { newId ->
                                markOverlayCapsuleDraftPersisted(
                                    newId,
                                    fingerprint,
                                    ContentModeValues.NOTE,
                                )
                                Result.success(newId)
                            },
                            onFailure = { Result.failure(it) },
                        )
                }
            }
            else -> Result.success(id)
        }
    }

    private fun markOverlayCapsuleDraftPersisted(
        resolvedId: Long,
        fingerprint: String,
        storedMode: String,
    ) {
        activeNoteId = resolvedId
        if (draftNoteIdCreatedThisSession == null) {
            draftNoteIdCreatedThisSession = resolvedId
        }
        overlayDraftContentMode = storedMode
        lastOverlayCapsulesFingerprint = fingerprint
        lastPersistedTrimmed = trimmedNonBlankContent(_draft.value)
        attachPendingVoiceToCapsule(resolvedId)
    }

    private fun captureActiveIdFromUpsert(result: Result<Long?>, trimmed: String) {
        result.onSuccess { newId ->
            if (newId != null) {
                activeNoteId = newId
                if (draftNoteIdCreatedThisSession == null) {
                    draftNoteIdCreatedThisSession = newId
                }
                lastPersistedTrimmed = trimmed
                attachPendingVoiceToCapsule(newId)
            }
        }
    }

    private fun resolveOverlayInputMethod(): String =
        if (!voiceContributionInSession) InputMethodValues.MANUAL else InputMethodValues.MIXED

    private fun resolveNavInputMethod(): String = resolveOverlayInputMethod()

    fun saveForNavSource(navSourceKey: String, allowTodoToNoteConversion: Boolean = false) {
        performSave {
            val source = FlashNoteRepository.navSourceToPersistedSource(navSourceKey)
            when (backend) {
                is QuickCaptureBackend.FlashNotes -> {
                    if (initialEditNoteId != null) {
                        backend.repository.updateExisting(initialEditNoteId, _draft.value)
                    } else {
                        backend.repository.insertNew(_draft.value, source)
                    }
                }
                is QuickCaptureBackend.Capsules -> {
                    val editorMode = _editorMode.value
                    if (initialEditNoteId == null) {
                        if (editorMode == ContentModeValues.TODO) {
                            backend.repository.insertTodoCapsule(
                                lines = todoLineDraftsFromRows(),
                                capsuleType = _selectedCapsuleType.value,
                                inputMethod = resolveNavInputMethod(),
                                source = source,
                            ).map { }
                        } else {
                            backend.repository.upsertNoteWithMedia(
                                id = null,
                                rawContent = _draft.value,
                                capsuleType = _selectedCapsuleType.value,
                                inputMethod = resolveNavInputMethod(),
                                source = source,
                                items = mediaDraftsFromState(),
                            ).map { }
                        }
                    } else {
                        val loadedMode = _loadedContentMode.value
                        when {
                            loadedMode == ContentModeValues.TODO &&
                                editorMode == ContentModeValues.NOTE &&
                                !allowTodoToNoteConversion ->
                                Result.failure(IllegalStateException("todo_to_note_confirm_required"))
                            loadedMode == ContentModeValues.TODO &&
                                editorMode == ContentModeValues.NOTE ->
                                backend.repository.updateExistingNoteWithMedia(
                                    initialEditNoteId,
                                    _draft.value,
                                    _selectedCapsuleType.value,
                                    mediaDraftsFromState(),
                                )
                            editorMode == ContentModeValues.TODO ->
                                backend.repository.replaceTodoItems(
                                    initialEditNoteId,
                                    todoLineDraftsFromRows(),
                                    _selectedCapsuleType.value,
                                )
                            else ->
                                backend.repository.updateExistingNoteWithMedia(
                                    initialEditNoteId,
                                    _draft.value,
                                    _selectedCapsuleType.value,
                                    mediaDraftsFromState(),
                                )
                        }
                    }
                }
            }
        }
    }

    /** Overlay: flush latest draft to DB, then succeed (toast + finish) or show error. */
    fun saveForOverlaySource(overlaySourceLabel: String) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            try {
                if (trimmedNonBlankContent(_draft.value) == null) {
                    _errorMessage.value = messageForSaveFailure(emptyContentThrowable())
                    return@launch
                }
                overlayAutoSaveJob?.cancel()
                overlayVolumeIdleAutosaveJob?.cancel()
                val result = overlaySaveMutex.withLock {
                    persistOverlayDraftLocked(overlaySourceLabel)
                }
                result.fold(
                    onSuccess = { _saveSucceeded.emit(Unit) },
                    onFailure = { e -> _errorMessage.value = messageForSaveFailure(e) },
                )
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun emptyContentThrowable(): Throwable =
        if (isCapsuleBackend) EmptyCapsuleContentException() else EmptyNoteContentException()

    private fun performSave(block: suspend () -> Result<*>) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            val result = block()
            _isSaving.value = false
            result.fold(
                onSuccess = { _saveSucceeded.emit(Unit) },
                onFailure = { e -> _errorMessage.value = messageForSaveFailure(e) },
            )
        }
    }

    private fun messageForSaveFailure(e: Throwable): String =
        when (e) {
            is EmptyNoteContentException, is EmptyCapsuleContentException ->
                getApplication<Application>().getString(R.string.flash_note_error_empty)
            is EmptyTodoItemsException ->
                getApplication<Application>().getString(R.string.todo_empty_error)
            is IllegalStateException ->
                when {
                    e.message == "todo_mode_media_not_supported" ->
                        getApplication<Application>().getString(R.string.flash_note_media_not_supported_for_todo)
                    e.message?.startsWith("invalid_media_reference:") == true ||
                        e.message?.startsWith("missing_media_reference:") == true ->
                        getApplication<Application>().getString(R.string.flash_note_media_reference_invalid)
                    else ->
                        getApplication<Application>().getString(R.string.flash_note_error_save_failed)
                }
            else ->
                getApplication<Application>().getString(R.string.flash_note_error_save_failed)
        }

    override fun onCleared() {
        navEditAutoSaveJob?.cancel()
        speechRecognizerHostContext = null
        volumeHoldReleaseCollectJob?.cancel()
        volumeHoldReleaseCollectJob = null
        stopVolumeHoldVoiceForSessionReset()
        sherpaVoice?.release()
        voiceManager?.stopListening()
        voiceManager = null
        super.onCleared()
    }

    companion object {
        private const val TAG = "FlashNoteVM"
        private const val OVERLAY_AUTOSAVE_DEBOUNCE_MS = 600L
        private const val NAV_EDIT_AUTOSAVE_DEBOUNCE_MS = 450L
        const val VOICE_WAVE_POINT_COUNT = 960
        private const val VOICE_PCM_PREVIEW_POINTS = 48
        private const val VOICE_RMS_SYNTH_POINTS = 32
    }
}

private fun isKnownCapsuleTypeForUi(value: String): Boolean =
    value == CapsuleTypeValues.RED ||
        value == CapsuleTypeValues.ORANGE ||
        value == CapsuleTypeValues.YELLOW ||
        value == CapsuleTypeValues.GREEN ||
        value == CapsuleTypeValues.BLUE

class FlashNoteViewModelFactory(
    private val application: Application,
    private val backend: QuickCaptureBackend,
    private val initialEditNoteId: Long?,
    private val newNoteDisplaySource: String?,
    private val enableOverlayAutoSave: Boolean = false,
    private val reminderRepository: ReminderRepository? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashNoteViewModel::class.java))
        return FlashNoteViewModel(
            application,
            backend,
            initialEditNoteId,
            newNoteDisplaySource,
            enableOverlayAutoSave,
            reminderRepository,
            overlayVolumeIdleAutosaveMsForTests = null,
        ) as T
    }
}

@OptIn(FlowPreview::class)
class FlashNoteListViewModel(
    private val backend: QuickCaptureBackend,
    private val reminderRepository: ReminderRepository? = null,
) : ViewModel() {

    private val _capsuleTypeFilter = MutableStateFlow(CapsuleTypeValues.ALL)
    val capsuleTypeFilter: StateFlow<String> = _capsuleTypeFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val searchDebounced = _searchQuery
        .debounce(250L)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val items: StateFlow<List<FlashNoteItem>> = when (backend) {
        is QuickCaptureBackend.FlashNotes ->
            backend.repository.observeAllDesc()
        is QuickCaptureBackend.Capsules ->
            combine(
                backend.repository.observeActiveDesc(),
                backend.repository.observeTodoProgressAll(),
                backend.repository.observeActiveFirstMediaUris(),
                _capsuleTypeFilter,
                searchDebounced,
            ) { capsules, todoProgressMap, mediaMap, typeKey, search ->
                capsules.asSequence()
                    .filter { typeKey == CapsuleTypeValues.ALL || it.capsuleType == typeKey }
                    .filter {
                        search.isBlank() || it.content.contains(search, ignoreCase = true)
                    }
                    .map { capsule ->
                        val progress = todoProgressMap[capsule.id]
                        capsule.toFlashNoteItem().copy(
                            todoTotalCount = progress?.totalCount,
                            todoCompletedCount = progress?.completedCount,
                            firstMediaUri = mediaMap[capsule.id].takeUnless {
                                capsule.contentMode == ContentModeValues.TODO
                            },
                        )
                    }
                    .toList()
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setCapsuleTypeFilter(typeKey: String) {
        _capsuleTypeFilter.value = typeKey
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            when (backend) {
                is QuickCaptureBackend.FlashNotes -> backend.repository.deleteById(id)
                is QuickCaptureBackend.Capsules -> {
                    reminderRepository?.cancelAllForCapsule(id)
                    backend.repository.softDeleteById(id)
                }
            }
        }
    }
}

class FlashNoteListViewModelFactory(
    private val backend: QuickCaptureBackend,
    private val reminderRepository: ReminderRepository? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashNoteListViewModel::class.java))
        return FlashNoteListViewModel(backend, reminderRepository) as T
    }
}
