package com.example.minddump.trigger.data

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Coordinates "hold volume key → talk → release to stop" between [android.accessibilityservice.AccessibilityService]
 * (which sees key up) and in-process UI (overlay activity).
 */
object VolumeHoldVoiceNotifier {
    private val idGen = AtomicLong(0L)

    @Volatile
    private var activeSessionId: Long = 0L

    /** Latest key-up session id for clients that subscribed after the [SharedFlow] emission. */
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

    /**
     * Returns true once if key-up was observed for [sessionId] before the UI subscribed to the flow.
     */
    fun consumeKeyUpIfMatches(sessionId: Long): Boolean {
        if (lastKeyUpSessionId == sessionId) {
            lastKeyUpSessionId = -1L
            return true
        }
        return false
    }
}
