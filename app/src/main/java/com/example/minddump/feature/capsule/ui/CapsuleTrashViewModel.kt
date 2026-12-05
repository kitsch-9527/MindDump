package com.example.minddump.feature.capsule.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import com.example.minddump.feature.flashnote.domain.toFlashNoteItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CapsuleTrashViewModel(
    private val repository: CapsuleRepository,
) : ViewModel() {

    val deletedItems: StateFlow<List<FlashNoteItem>> =
        repository.observeDeletedDesc()
            .map { list -> list.map { it.toFlashNoteItem() } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(id: Long) {
        viewModelScope.launch {
            repository.restoreById(id)
        }
    }

    fun permanentlyDelete(id: Long) {
        viewModelScope.launch {
            repository.deleteHardById(id)
        }
    }

    /**
     * Permanently removes soft-deleted capsules older than [retentionMillis] from their
     * [com.example.minddump.feature.capsule.data.local.FlashCapsuleEntity.deletedAt] timestamp.
     */
    fun purgeSoftDeletedOlderThan(retentionMillis: Long) {
        viewModelScope.launch {
            repository.purgeSoftDeletedOlderThan(retentionMillis)
        }
    }
}

class CapsuleTrashViewModelFactory(
    private val repository: CapsuleRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CapsuleTrashViewModel::class.java))
        return CapsuleTrashViewModel(repository) as T
    }
}
