package com.example.minddump.feature.flashnote.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.R
import com.example.minddump.feature.flashnote.data.EmptyNoteContentException
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FlashNoteViewModel(
    application: Application,
    private val repository: FlashNoteRepository,
    private val initialEditNoteId: Long?,
    newNoteDisplaySource: String?
) : AndroidViewModel(application) {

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

    fun saveForOverlaySource(overlaySourceLabel: String) {
        performSave {
            val source = FlashNoteRepository.overlaySourceLabelToPersistedSource(overlaySourceLabel)
            if (initialEditNoteId != null) {
                repository.updateExisting(initialEditNoteId, _draft.value)
            } else {
                repository.insertNew(_draft.value, source)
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
}

class FlashNoteViewModelFactory(
    private val application: Application,
    private val repository: FlashNoteRepository,
    private val initialEditNoteId: Long?,
    private val newNoteDisplaySource: String?
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(FlashNoteViewModel::class.java))
        return FlashNoteViewModel(
            application,
            repository,
            initialEditNoteId,
            newNoteDisplaySource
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
