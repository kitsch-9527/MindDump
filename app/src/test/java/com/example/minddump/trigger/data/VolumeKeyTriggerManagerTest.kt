package com.example.minddump.trigger.data

import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyTriggerManagerTest {
    @Test
    fun longPress_triggersSingleEvent() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 650L)
        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }

        manager.onPressStart(timestampMs = 0L)
        manager.onPressEnd(timestampMs = 800L)

        val event = withTimeout(1_000L) { eventDeferred.await() }
        assertNotNull(event.traceId)
        assertEquals("VOLUME_KEY", event.source.name)
    }

    @Test
    fun twoSequentialLongPresses_emitTwoDistinctEvents() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 50L)

        val first = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }
        manager.onPressStart(0L)
        manager.onPressEnd(100L)
        val e1 = withTimeout(1_000L) { first.await() }
        assertNotNull(e1.traceId)

        val second = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }
        manager.onPressStart(500L)
        manager.onPressEnd(600L)
        val e2 = withTimeout(1_000L) { second.await() }
        assertNotNull(e2.traceId)
    }

    @Test
    fun shortPress_doesNotEmitEvent() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 300L)

        manager.onPressStart(0L)
        manager.onPressEnd(120L)

        val event = withTimeoutOrNull(100L) { manager.events.first() }
        assertNull(event)
    }

    @Test
    fun repeatedDown_withoutRelease_stillEmitsOnce() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 300L)
        val first = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }

        manager.onPressStart(0L)
        manager.onPressStart(120L)
        manager.onPressStart(360L)
        val event = withTimeout(1_000L) { first.await() }
        assertNotNull(event.traceId)

        val second = withTimeoutOrNull(100L) { manager.events.first() }
        assertNull(second)
    }

    @Test
    fun shortPress_pressEndRequestsVolumeReplay() {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 300L)
        manager.onPressStart(0L)
        assertTrue(manager.onPressEnd(120L))
    }

    @Test
    fun longPress_pressEndDoesNotRequestVolumeReplay() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 300L)
        val deferred = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }
        manager.onPressStart(0L)
        val replay = manager.onPressEnd(400L)
        assertNotNull(withTimeout(1_000L) { deferred.await() })
        assertFalse(replay)
    }

    @Test
    fun longPressViaRepeatedDown_pressEndDoesNotRequestVolumeReplay() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 300L)
        val deferred = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }
        manager.onPressStart(0L)
        manager.onPressStart(120L)
        manager.onPressStart(360L)
        assertNotNull(withTimeout(1_000L) { deferred.await() })
        assertFalse(manager.onPressEnd(500L))
    }

    @Test
    fun updateThreshold_appliesToFollowingGesture() = runBlocking {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 650L)
        manager.updateLongPressThresholdMs(900L)

        manager.onPressStart(0L)
        assertTrue(manager.onPressEnd(700L))

        val deferred = async(start = CoroutineStart.UNDISPATCHED) { manager.events.first() }
        manager.onPressStart(1_000L)
        assertFalse(manager.onPressEnd(1_950L))
        assertNotNull(withTimeout(1_000L) { deferred.await() })
    }
}
