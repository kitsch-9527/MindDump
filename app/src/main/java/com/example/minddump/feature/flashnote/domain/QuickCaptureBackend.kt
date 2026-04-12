package com.example.minddump.feature.flashnote.domain

import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.flashnote.data.FlashNoteRepository

/**
 * Persists quick capture either to legacy [flash_notes] or to [flash_capsules] (Phase 1 target).
 */
sealed class QuickCaptureBackend {
    data class FlashNotes(val repository: FlashNoteRepository) : QuickCaptureBackend()

    data class Capsules(val repository: CapsuleRepository) : QuickCaptureBackend()
}
