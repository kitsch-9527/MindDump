package com.minddump.app

import com.minddump.service.EXTRA_OPEN_CAPSULE_DETAIL_ID
import com.minddump.service.EXTRA_OPEN_ROUTE
import com.minddump.service.TRIGGER_SOURCE_SIDEBAR
import org.junit.Assert.assertEquals
import org.junit.Test

class MainActivityTest {

    /**
     * Verifies that the intent extra constant used by [MainActivity] to receive
     * "open capsule detail" requests from service-layer notifications matches the
     * actual value defined in [com.minddump.service.TriggerNavigationConstants].
     *
     * This constant is consumed in [MainActivity.consumeOpenCapsuleDetailArgs]
     * via [android.content.Intent.getStringExtra].
     */
    @Test
    fun `EXTRA_OPEN_CAPSULE_DETAIL_ID has correct value`() {
        assertEquals(
            "com.minddump.extra.OPEN_CAPSULE_DETAIL_ID",
            EXTRA_OPEN_CAPSULE_DETAIL_ID,
        )
    }

    /**
     * Verifies that the constant value is non-empty, since it is later trimmed
     * and checked for emptiness in [MainActivity.consumeOpenCapsuleDetailArgs].
     */
    @Test
    fun `EXTRA_OPEN_CAPSULE_DETAIL_ID is non-empty`() {
        assert(EXTRA_OPEN_CAPSULE_DETAIL_ID.isNotBlank()) {
            "EXTRA_OPEN_CAPSULE_DETAIL_ID must not be blank"
        }
    }

    @Test
    fun `EXTRA_OPEN_ROUTE has correct value`() {
        assertEquals("com.minddump.extra.OPEN_ROUTE", EXTRA_OPEN_ROUTE)
    }

    @Test
    fun `TRIGGER_SOURCE_SIDEBAR has correct value`() {
        assertEquals("sidebar", TRIGGER_SOURCE_SIDEBAR)
    }
}
