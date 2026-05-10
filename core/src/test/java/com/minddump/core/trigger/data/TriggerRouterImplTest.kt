package com.minddump.core.trigger.data

import com.minddump.core.domain.TriggerSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TriggerRouterImplTest {

    @Test
    fun `routeFromTrigger with volumeKey sets VOLUME_KEY source`() {
        val router = TriggerRouterImpl()

        router.routeFromTrigger("volume_key", "trace-123")

        val intent = router.latestIntent.value
        assertNotNull("intent should not be null", intent)
        assertEquals(TriggerSource.VOLUME_KEY, intent?.source)
        assertEquals("trace-123", intent?.traceId)
    }

    @Test
    fun `routeFromTrigger with tile sets TILE source`() {
        val router = TriggerRouterImpl()

        router.routeFromTrigger("tile", "trace-456")

        val intent = router.latestIntent.value
        assertNotNull("intent should not be null", intent)
        assertEquals(TriggerSource.TILE, intent?.source)
    }

    @Test
    fun `routeFromTrigger with notification sets NOTIFICATION source`() {
        val router = TriggerRouterImpl()

        router.routeFromTrigger("notification", "trace-789")

        val intent = router.latestIntent.value
        assertNotNull("intent should not be null", intent)
        assertEquals(TriggerSource.NOTIFICATION, intent?.source)
    }

    @Test
    fun `routeFromTrigger with app_shortcut_panel sets APP_SHORTCUT_PANEL source`() {
        val router = TriggerRouterImpl()

        router.routeFromTrigger("app_shortcut_panel", "trace-000")

        val intent = router.latestIntent.value
        assertNotNull("intent should not be null", intent)
        assertEquals(TriggerSource.APP_SHORTCUT_PANEL, intent?.source)
    }

    @Test
    fun `routeFromTrigger with unknown source defaults to NOTIFICATION`() {
        val router = TriggerRouterImpl()

        router.routeFromTrigger("unknown_trigger_source", "trace-111")

        val intent = router.latestIntent.value
        assertNotNull("intent should not be null", intent)
        assertEquals("unknown source should default to NOTIFICATION", TriggerSource.NOTIFICATION, intent?.source)
    }

    @Test
    fun `consumeCurrentIntent clears the intent`() {
        val router = TriggerRouterImpl()
        router.routeFromTrigger("volume_key", "trace-1")
        assertNotNull("intent should be set before consume", router.latestIntent.value)

        router.consumeCurrentIntent()

        assertNull("intent should be cleared after consume", router.latestIntent.value)
    }

    @Test
    fun `requestOpenCapsuleDetail sets pending request`() {
        val router = TriggerRouterImpl()

        router.requestOpenCapsuleDetail("capsule-123")

        val request = router.pendingCapsuleDetailRequest.value
        assertNotNull("pending request should not be null", request)
        assertEquals("capsuleId should match", "capsule-123", request?.capsuleId)
    }

    @Test
    fun `consumePendingCapsuleDetail clears pending request`() {
        val router = TriggerRouterImpl()
        router.requestOpenCapsuleDetail("capsule-456")
        assertNotNull("pending request should be set before consume", router.pendingCapsuleDetailRequest.value)

        router.consumePendingCapsuleDetail()

        assertNull("pending request should be cleared after consume", router.pendingCapsuleDetailRequest.value)
    }
}
