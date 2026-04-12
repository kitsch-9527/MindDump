package com.example.minddump.feature.flashnote.ui

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.R
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.feature.capsule.data.EmptyCapsuleContentException
import com.example.minddump.feature.capsule.data.ReminderRepository
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.flashnote.data.EmptyNoteContentException
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.trimmedNonBlankContent
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import com.example.minddump.feature.flashnote.domain.toFlashNoteItem
import com.example.minddump.feature.quickinput.VoiceRecognitionManager
import com.example.minddump.settings.DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
import com.example.minddump.settings.MAX_VOLUME_IDLE_AUTOSAVE_MS
import com.example.minddump.settings.MIN_VOLUME_IDLE_AUTOSAVE_MS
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
    /** Idle auto-save delay after last edit for volume-key overlay only; default 3 minutes. */
    idleAutosaveMs: Long = DEFAULT_VOLUME_IDLE_AUTOSAVE_MS,
) : AndroidViewModel(application) {

    private val isCapsuleBackend: Boolean = backend is QuickCaptureBackend.Capsules

    private var overlayVolumeIdleAutosaveMs: Long = idleAutosaveMs

    private val overlaySourceLabel: String? =
        if (enableOverlayAutoSave && initialEditNoteId == null) newNoteDisplaySource else null

    private val _displaySource = MutableStateFlow(
        if (initialEditNoteId != null) "" else (newNoteDisplaySource ?: ""),
    )
    val displaySource: StateFlow<String> = _displaySource.asStateFlow()

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    private val _selectedCapsuleType = MutableStateFlow(CapsuleTypeValues.GRAY)
    val selectedCapsuleType: StateFlow<String> = _selectedCapsuleType.asStateFlow()

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private var voiceContributionInSession: Boolean = false
    private var voiceManager: VoiceRecognitionManager? = null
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

    private val _saveSucceeded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saveSucceeded: SharedFlow<Unit> = _saveSucceeded.asSharedFlow()

    private val overlaySaveMutex = Mutex()
    private var overlayAutoSaveJob: Job? = null
    private var overlayVolumeIdleAutosaveJob: Job? = null
    private var activeNoteId: Long? = null
    private var lastPersistedTrimmed: String? = null
    private var draftNoteIdCreatedThisSession: Long? = null
    /** After explicit cancel: skip [flushOverlayDraftNow] so onStop does not re-insert the draft. */
    private var overlaySessionDiscarded: Boolean = false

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
    }

    private fun applyLoadedCapsule(capsule: FlashCapsule) {
        _draft.value = capsule.content
        _displaySource.value = capsule.source
        _selectedCapsuleType.value = capsule.capsuleType
    }

    fun onSelectedCapsuleTypeChange(type: String) {
        if (!isCapsuleBackend) return
        if (!isKnownCapsuleTypeForUi(type)) return
        _selectedCapsuleType.value = type
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
    }

    fun onVoiceToggle() {
        if (!isCapsuleBackend) return
        if (_isVoiceListening.value) {
            voiceManager?.stopListening()
            _isVoiceListening.value = false
            return
        }
        val manager = ensureVoiceManager() ?: return
        if (!manager.isAvailable()) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.capsule_voice_unavailable)
            return
        }
        _errorMessage.value = null
        val host = speechRecognizerHostContext ?: getApplication<Application>()
        if (!manager.startListening(host)) {
            _errorMessage.value =
                getApplication<Application>().getString(R.string.capsule_voice_unavailable)
            return
        }
        _isVoiceListening.value = true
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
                _isVoiceListening.value = false
            },
            onError = {
                voiceManager?.stopListening()
                _isVoiceListening.value = false
                _errorMessage.value =
                    getApplication<Application>().getString(R.string.capsule_voice_error)
            },
        )
        return voiceManager
    }

    private fun appendVoiceFinal(text: String) {
        val chunk = text.trim()
        if (chunk.isEmpty()) return
        voiceContributionInSession = true
        val prefix = _draft.value.trimEnd()
        val sep = if (prefix.isEmpty()) "" else " "
        _draft.value = prefix + sep + chunk
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
    }

    fun onDraftChange(text: String) {
        _draft.value = text
        _errorMessage.value = null
        if (overlaySourceLabel != null) {
            scheduleOverlayDebouncedSave()
            scheduleVolumeKeyIdleAutosaveIfNeeded()
        }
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
        }
    }

    /**
     * [android.app.Activity.onNewIntent] path: same overlay Activity instance is reused
     * (e.g. SINGLE_TOP); clear in-memory draft and session ids so each trigger starts empty.
     */
    suspend fun resetOverlaySessionForNewTrigger(newIdleAutosaveMs: Long) {
        if (!enableOverlayAutoSave) return
        overlayAutoSaveJob?.cancel()
        overlayVolumeIdleAutosaveJob?.cancel()
        voiceManager?.stopListening()
        _isVoiceListening.value = false
        voiceContributionInSession = false
        overlaySaveMutex.withLock {
            overlaySessionDiscarded = false
            activeNoteId = null
            draftNoteIdCreatedThisSession = null
            lastPersistedTrimmed = null
            overlayVolumeIdleAutosaveMs = newIdleAutosaveMs.coerceIn(
                MIN_VOLUME_IDLE_AUTOSAVE_MS,
                MAX_VOLUME_IDLE_AUTOSAVE_MS,
            )
            _draft.value = ""
            _errorMessage.value = null
            _selectedCapsuleType.value = CapsuleTypeValues.GRAY
        }
    }

    private suspend fun persistOverlayDraftLocked(overlaySourceLabel: String): Result<Long?> {
        val source = FlashNoteRepository.overlaySourceLabelToPersistedSource(overlaySourceLabel)
        val trimmed = trimmedNonBlankContent(_draft.value)
        if (trimmed == null) {
            return Result.success(activeNoteId)
        }
        if (trimmed == lastPersistedTrimmed && activeNoteId != null) {
            return Result.success(activeNoteId)
        }
        return when (backend) {
            is QuickCaptureBackend.FlashNotes ->
                backend.repository.upsertDraft(activeNoteId, _draft.value, source).also { result ->
                    captureActiveIdFromUpsert(result, trimmed)
                }
            is QuickCaptureBackend.Capsules ->
                backend.repository.upsertDraft(
                    id = activeNoteId,
                    rawContent = _draft.value,
                    capsuleType = _selectedCapsuleType.value,
                    inputMethod = resolveOverlayInputMethod(),
                    source = source,
                ).also { result ->
                    captureActiveIdFromUpsert(result, trimmed)
                }
        }
    }

    private fun captureActiveIdFromUpsert(result: Result<Long?>, trimmed: String) {
        result.onSuccess { newId ->
            if (newId != null) {
                activeNoteId = newId
                if (draftNoteIdCreatedThisSession == null) {
                    draftNoteIdCreatedThisSession = newId
                }
                lastPersistedTrimmed = trimmed
            }
        }
    }

    private fun resolveOverlayInputMethod(): String =
        if (!voiceContributionInSession) InputMethodValues.MANUAL else InputMethodValues.MIXED

    private fun resolveNavInputMethod(): String = resolveOverlayInputMethod()

    fun saveForNavSource(navSourceKey: String) {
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
                    if (initialEditNoteId != null) {
                        backend.repository.updateExisting(
                            initialEditNoteId,
                            _draft.value,
                            _selectedCapsuleType.value,
                        )
                    } else {
                        backend.repository.insertNew(
                            rawContent = _draft.value,
                            capsuleType = _selectedCapsuleType.value,
                            inputMethod = resolveNavInputMethod(),
                            source = source,
                        )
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
            else ->
                getApplication<Application>().getString(R.string.flash_note_error_save_failed)
        }

    override fun onCleared() {
        speechRecognizerHostContext = null
        voiceManager?.stopListening()
        voiceManager = null
        super.onCleared()
    }

    private companion object {
        const val TAG = "FlashNoteVM"
        const val OVERLAY_AUTOSAVE_DEBOUNCE_MS = 600L
    }
}

private fun isKnownCapsuleTypeForUi(value: String): Boolean =
    value == CapsuleTypeValues.RED ||
        value == CapsuleTypeValues.ORANGE ||
        value == CapsuleTypeValues.YELLOW ||
        value == CapsuleTypeValues.GREEN ||
        value == CapsuleTypeValues.BLUE ||
        value == CapsuleTypeValues.GRAY

class FlashNoteViewModelFactory(
    private val application: Application,
    private val backend: QuickCaptureBackend,
    private val initialEditNoteId: Long?,
    private val newNoteDisplaySource: String?,
    private val enableOverlayAutoSave: Boolean = false,
    private val overlayVolumeIdleAutosaveMs: Long = DEFAULT_VOLUME_IDLE_AUTOSAVE_MS,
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
            overlayVolumeIdleAutosaveMs,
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
                _capsuleTypeFilter,
                searchDebounced,
            ) { capsules, typeKey, search ->
                capsules.asSequence()
                    .filter { typeKey == CapsuleTypeValues.ALL || it.capsuleType == typeKey }
                    .filter {
                        search.isBlank() || it.content.contains(search, ignoreCase = true)
                    }
                    .map { it.toFlashNoteItem() }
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
