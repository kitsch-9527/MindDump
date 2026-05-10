package com.minddump.service

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object VolumeHoldVoiceNotifier {
    private val idGen = AtomicLong(0L)

    @Volatile
    private var activeSessionId: Long = 0L

    @Volatile
    private var lastKeyUpSessionId: Long = -1L

    private val releases = MutableSharedFlow<Long>(extraBufferCapacity = 8)

    val volumeKeyReleased: SharedFlow<Long> = releases.asSharedFlow()

    fun allocateSessionForLaunch(): Long {
        lastKeyUpSessionId = -1L
        val id = idGen.incrementAndGet()
        activeSessionId = id
        return id
    }

    fun notifyVolumeTriggerKeyUp() {
        val id = activeSessionId
        if (id == 0L) return
        lastKeyUpSessionId = id
        releases.tryEmit(id)
        activeSessionId = 0L
    }

    fun consumeKeyUpIfMatches(sessionId: Long): Boolean {
        if (lastKeyUpSessionId == sessionId) {
            lastKeyUpSessionId = -1L
            return true
        }
        return false
    }
}
