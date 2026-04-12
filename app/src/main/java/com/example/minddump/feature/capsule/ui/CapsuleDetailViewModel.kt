package com.example.minddump.feature.capsule.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.ReminderRepository
import com.example.minddump.feature.capsule.domain.FlashCapsule
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReminderListUi(
    val id: Long,
    val remindAtMillis: Long,
    val status: String,
)

class CapsuleDetailViewModel(
    private val repository: CapsuleRepository,
    private val reminderRepository: ReminderRepository,
    private val capsuleId: Long,
) : ViewModel() {

    private val _capsule = MutableStateFlow<FlashCapsule?>(null)
    val capsule: StateFlow<FlashCapsule?> = _capsule.asStateFlow()

    val reminders: StateFlow<List<ReminderListUi>> =
        reminderRepository.observeByCapsule(capsuleId)
            .map { list ->
                list.map { ReminderListUi(it.id, it.remindAtMillis, it.status) }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _capsule.value = repository.getById(capsuleId)
        }
    }

    fun scheduleReminderAt(atMillis: Long, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = reminderRepository.scheduleReminder(
                capsuleId = capsuleId,
                remindAtMillis = atMillis,
                timezoneId = ZoneId.systemDefault().id,
            ).map { }
            refresh()
            onDone(result)
        }
    }

    fun softDelete(onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            reminderRepository.cancelAllForCapsule(capsuleId)
            onResult(repository.softDeleteById(capsuleId))
        }
    }
}

class CapsuleDetailViewModelFactory(
    private val repository: CapsuleRepository,
    private val reminderRepository: ReminderRepository,
    private val capsuleId: Long,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CapsuleDetailViewModel::class.java))
        return CapsuleDetailViewModel(repository, reminderRepository, capsuleId) as T
    }
}
