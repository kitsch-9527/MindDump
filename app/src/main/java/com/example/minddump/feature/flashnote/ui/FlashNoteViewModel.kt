package com.example.minddump.feature.flashnote.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.R
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.settings.DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
import com.example.minddump.settings.MAX_VOLUME_IDLE_AUTOSAVE_MS
import com.example.minddump.settings.MIN_VOLUME_IDLE_AUTOSAVE_MS
import com.example.minddump.feature.flashnote.data.EmptyNoteContentException
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.trimmedNonBlankContent
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FlashNoteViewModel(
    application: Application,
    private val repository: FlashNoteRepository,
    private val initialEditNoteId: Long?,
    newNoteDisplaySource: String?,
    private val enableOverlayAutoSave: Boolean = false,
    /** Idle auto-save delay after last edit for volume-key overlay only; default 3 minutes. */
    idleAutosaveMs: Long = DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
) : AndroidViewModel(application) {

    private var overlayVolumeIdleAutosaveMs: Long = idleAutosaveMs

    private val overlaySourceLabel: String? =
        if (enableOverlayAutoSave && initialEditNoteId == null) newNoteDisplaySource else null

    private val _displaySource = MutableStateFlow(
        if (initialEditNoteId != null) "" else (newNoteDisplaySource ?: "")
    )
    val displaySource: StateFlow<String> = _displaySource.asStateFlow()

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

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
                val item = repository.getById(id) ?: return@launch
                _draft.value = item.content
                _displaySource.value = item.source
            }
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
            repository.deleteById(id)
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
        overlaySaveMutex.withLock {
            overlaySessionDiscarded = false
            activeNoteId = null
            draftNoteIdCreatedThisSession = null
            lastPersistedTrimmed = null
            overlayVolumeIdleAutosaveMs = newIdleAutosaveMs.coerceIn(
                MIN_VOLUME_IDLE_AUTOSAVE_MS,
                MAX_VOLUME_IDLE_AUTOSAVE_MS
            )
            _draft.value = ""
            _errorMessage.value = null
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
        return repository.upsertDraft(activeNoteId, _draft.value, source).also { result ->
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
    }

    fun saveForNavSource(navSourceKey: String) {
        performSave {
            val source = FlashNoteRepository.navSourceToPersistedSource(navSourceKey)
            if (initialEditNoteId != null) {
                repository.updateExisting(initialEditNoteId, _draft.value)
            } else {
                repository.insertNew(_draft.value, source)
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
                    _errorMessage.value = messageForSaveFailure(EmptyNoteContentException())
                    return@launch
                }
                overlayAutoSaveJob?.cancel()
                overlayVolumeIdleAutosaveJob?.cancel()
                val result = overlaySaveMutex.withLock {
                    persistOverlayDraftLocked(overlaySourceLabel)
                }
                result.fold(
                    onSuccess = { _saveSucceeded.emit(Unit) },
                    onFailure = { e -> _errorMessage.value = messageForSaveFailure(e) }
                )
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun performSave(block: suspend () -> Result<*>) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            val result = block()
            _isSaving.value = false
            result.fold(
                onSuccess = { _saveSucceeded.emit(Unit) },
                onFailure = { e -> _errorMessage.value = messageForSaveFailure(e) }
            )
        }
    }

    private fun messageForSaveFailure(e: Throwable): String =
        when (e) {
            is EmptyNoteContentException ->
                getApplication<Application>().getString(R.string.flash_note_error_empty)
            else ->
                getApplication<Application>().getString(R.string.flash_note_error_save_failed)
        }

    private companion object {
        const val TAG = "FlashNoteVM"
        const val OVERLAY_AUTOSAVE_DEBOUNCE_MS = 600L
    }
}

class FlashNoteViewModelFactory(
    private val application: Application,
    private val repository: FlashNoteRepository,
    private val initialEditNoteId: Long?,
    private val newNoteDisplaySource: String?,
    private val enableOverlayAutoSave: Boolean = false,
    private val overlayVolumeIdleAutosaveMs: Long = DEFAULT_VOLUME_IDLE_AUTOSAVE_MS
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashNoteViewModel::class.java))
        return FlashNoteViewModel(
            application,
            repository,
            initialEditNoteId,
            newNoteDisplaySource,
            enableOverlayAutoSave,
            overlayVolumeIdleAutosaveMs
        ) as T
    }
}

class FlashNoteListViewModel(
    private val repository: FlashNoteRepository
) : ViewModel() {
    val items: StateFlow<List<FlashNoteItem>> = repository.observeAllDesc()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }
}

class FlashNoteListViewModelFactory(
    private val repository: FlashNoteRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashNoteListViewModel::class.java))
        return FlashNoteListViewModel(repository) as T
    }
}
