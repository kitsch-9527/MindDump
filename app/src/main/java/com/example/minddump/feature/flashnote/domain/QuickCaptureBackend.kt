package com.example.minddump.feature.flashnote.domain

import com.example.minddump.feature.capsule.data.CapsuleRepository

/** Persists quick capture to [flash_capsules] via [CapsuleRepository]. */
sealed class QuickCaptureBackend {
    abstract val repository: CapsuleRepository

    data class Capsules(override val repository: CapsuleRepository) : QuickCaptureBackend()
}
