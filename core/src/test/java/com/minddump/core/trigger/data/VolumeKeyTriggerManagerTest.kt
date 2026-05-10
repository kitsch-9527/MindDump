package com.minddump.core.trigger.data

import com.minddump.core.domain.TriggerSource
import com.minddump.core.model.TriggerEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyTriggerManagerTest {

    @Test
    fun `onPressEnd returns true before threshold and no event is emitted`() = runTest {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 500)

        val events = mutableListOf<TriggerEvent>()
        val collectJob = launch(Dispatchers.Unconfined) {
            manager.events.collect { events.add(it) }
        }

        manager.onPressStart(timestampMs = 1000)
        val shouldReplay = manager.onPressEnd(timestampMs = 1000 + 499) // 1ms before threshold

        collectJob.cancel()

        assertTrue("short press should return true (replay)", shouldReplay)
        assertTrue("no event should be emitted for a short press", events.isEmpty())
    }

    @Test
    fun `long press emits event and returns false for shouldReplay`() = runTest {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 500)

        val events = mutableListOf<TriggerEvent>()
        val collectJob = launch(Dispatchers.Unconfined) {
            manager.events.collect { events.add(it) }
        }

        manager.onPressStart(timestampMs = 1000)
        val shouldReplay = manager.onPressEnd(timestampMs = 1000 + 500) // exactly at threshold

        collectJob.cancel()

        assertFalse("long press should return false (no replay)", shouldReplay)
        assertEquals("one event should be emitted for a long press", 1, events.size)
        assertEquals(
            "emitted event source should be VOLUME_KEY",
            TriggerSource.VOLUME_KEY,
            events[0].source,
        )
    }

    @Test
    fun `cancelCurrentPress resets state and prevents event emission`() = runTest {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 500)

        val events = mutableListOf<TriggerEvent>()
        val collectJob = launch(Dispatchers.Unconfined) {
            manager.events.collect { events.add(it) }
        }

        manager.onPressStart(timestampMs = 1000)
        manager.cancelCurrentPress()

        // After cancel, onPressEnd should act like no press was in progress
        val shouldReplay = manager.onPressEnd(timestampMs = 1200)

        collectJob.cancel()

        assertFalse("after cancel, onPressEnd should return false", shouldReplay)
        assertTrue("no event should be emitted after cancel", events.isEmpty())
    }

    @Test
    fun `updateLongPressThresholdMs changes threshold behavior`() = runTest {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 1000)

        manager.updateLongPressThresholdMs(200)

        val events = mutableListOf<TriggerEvent>()
        val collectJob = launch(Dispatchers.Unconfined) {
            manager.events.collect { events.add(it) }
        }

        // 300ms press should exceed the new 200ms threshold
        manager.onPressStart(timestampMs = 1000)
        val shouldReplay = manager.onPressEnd(timestampMs = 1000 + 300)

        collectJob.cancel()

        assertFalse("press exceeding new lower threshold should not replay", shouldReplay)
        assertEquals("event should be emitted after threshold update", 1, events.size)
    }

    @Test
    fun `onPressEnd without onPressStart returns false`() {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 500)

        val shouldReplay = manager.onPressEnd(timestampMs = 1000)

        assertFalse("onPressEnd without prior onPressStart should return false", shouldReplay)
    }

    @Test
    fun `onPressStart after cancelCurrentPress starts fresh`() = runTest {
        val manager = VolumeKeyTriggerManager(longPressThresholdMs = 500)

        // Start and cancel first press
        manager.onPressStart(timestampMs = 1000)
        manager.cancelCurrentPress()

        // Start a new press
        val events = mutableListOf<TriggerEvent>()
        val collectJob = launch(Dispatchers.Unconfined) {
            manager.events.collect { events.add(it) }
        }

        manager.onPressStart(timestampMs = 2000)
        val shouldReplay = manager.onPressEnd(timestampMs = 2000 + 499) // Still short press

        collectJob.cancel()

        assertTrue("new press should work after cancel", shouldReplay)
        assertTrue("no event for a short press", events.isEmpty())
    }
}
