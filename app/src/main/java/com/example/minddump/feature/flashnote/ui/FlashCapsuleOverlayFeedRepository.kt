package com.example.minddump.feature.flashnote.ui

import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.ReminderRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

/**
 * Aggregates active (non-deleted) capsules with upcoming active reminders into a single feed
 * for the overlay info panel.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FlashCapsuleOverlayFeedRepository(
    private val capsuleRepository: CapsuleRepository,
    private val reminderRepository: ReminderRepository,
    private val nowMillisFlow: Flow<Long> = defaultOverlayNowTicker(),
) {
    fun observeOverlayItems(): Flow<List<OverlayCapsuleItem>> {
        val remindersForCurrentWindow = nowMillisFlow.flatMapLatest { now ->
            reminderRepository.observeActiveUpcoming(now)
        }
        return combine(
            capsuleRepository.observeActiveDesc(),
            remindersForCurrentWindow,
            capsuleRepository.observeActiveTodoItemsByCapsule(),
            capsuleRepository.observeActiveFirstMediaUris(),
            capsuleRepository.observeActiveMediaTokenUriMaps(),
            ::mergeOverlayCapsuleItems,
        )
    }
}

/** Emits [System.currentTimeMillis] immediately, then on each tick so upcoming cutoffs refresh. */
internal fun defaultOverlayNowTicker(
    periodMillis: Long = 60_000L,
): Flow<Long> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(periodMillis)
    }
}
