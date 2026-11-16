package com.minddump.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ExactAlarmPolicyTest {

    @Test
    fun `pre api 31 always uses exact alarm`() {
        assertEquals(AlarmStrategy.EXACT, ExactAlarmPolicy.choose(30, canScheduleExact = false))
        assertEquals(AlarmStrategy.EXACT, ExactAlarmPolicy.choose(26, canScheduleExact = false))
    }

    @Test
    fun `api 31 with permission uses exact alarm`() {
        assertEquals(AlarmStrategy.EXACT, ExactAlarmPolicy.choose(31, canScheduleExact = true))
        assertEquals(AlarmStrategy.EXACT, ExactAlarmPolicy.choose(36, canScheduleExact = true))
    }

    @Test
    fun `api 31 without permission falls back to inexact window`() {
        assertEquals(
            AlarmStrategy.INEXACT_WINDOW,
            ExactAlarmPolicy.choose(31, canScheduleExact = false),
        )
        assertEquals(
            AlarmStrategy.INEXACT_WINDOW,
            ExactAlarmPolicy.choose(36, canScheduleExact = false),
        )
    }
}
