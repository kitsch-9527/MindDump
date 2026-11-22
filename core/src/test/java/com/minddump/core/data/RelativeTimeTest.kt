package com.minddump.core.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * RelativeTime（24 号 §3.3 派生表 / §6.1）：最近药丸时间片。
 * 纯 JVM 测试；固定时区避免本机环境漂移。
 */
class RelativeTimeTest {

    private val originTz = TimeZone.getDefault()
    private val originLocale = Locale.getDefault()

    @Before
    fun fixClock() {
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+08:00"))
        Locale.setDefault(Locale.CHINA)
    }

    @After
    fun restoreClock() {
        TimeZone.setDefault(originTz)
        Locale.setDefault(originLocale)
    }

    /** 2026-11-28 12:00:00 GMT+8 的 epoch ms（锚定 now，边界全部相对它推）。 */
    private fun at(y: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(y, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun underFiveMinutes_isJustNow() {
        val now = at(2026, 11, 28, 12, 0)
        assertEquals("刚刚", RelativeTime.relativeTime(now - 4 * 60_000L - 59_999L, now))
        // <5min 严格边界：满 5 分钟即分钟档。
        assertEquals("5分钟前", RelativeTime.relativeTime(now - 5 * 60_000L, now))
    }

    @Test
    fun underOneHour_isMinutesAgo() {
        val now = at(2026, 11, 28, 12, 0)
        // 5min 内归「刚刚」，1 分钟也不例外。
        assertEquals("刚刚", RelativeTime.relativeTime(now - 60_000L, now))
        assertEquals("6分钟前", RelativeTime.relativeTime(now - 6 * 60_000L, now))
        assertEquals("59分钟前", RelativeTime.relativeTime(now - 59 * 60_000L, now))
    }

    @Test
    fun sameDay_showsClock() {
        val now = at(2026, 11, 28, 18, 5)
        assertEquals("09:05", RelativeTime.relativeTime(at(2026, 11, 28, 9, 5), now))
        assertEquals("00:00", RelativeTime.relativeTime(at(2026, 11, 28, 0, 0), now))
        // 满 60 分钟仍当天 → 时钟档（<60min 不再约束当天判断）。
        assertEquals("11:00", RelativeTime.relativeTime(at(2026, 11, 28, 11, 0), now))
    }

    @Test
    fun yesterday_showsYesterday() {
        val now = at(2026, 11, 28, 0, 30)
        assertEquals("昨天", RelativeTime.relativeTime(at(2026, 11, 27, 23, 0), now))
        assertEquals("昨天", RelativeTime.relativeTime(at(2026, 11, 27, 0, 0), now))
    }

    @Test
    fun older_showsMonthDay() {
        val now = at(2026, 11, 28, 12, 0)
        assertEquals("11月26日", RelativeTime.relativeTime(at(2026, 11, 26, 23, 59), now))
        assertEquals("1月3日", RelativeTime.relativeTime(at(2026, 1, 3, 8, 0), now))
    }

    @Test
    fun futureInput_clampsToJustNow() {
        val now = at(2026, 11, 28, 12, 0)
        assertEquals("刚刚", RelativeTime.relativeTime(now + 60_000L, now))
    }

    @Test
    fun yearRollover_showsMonthDay() {
        val now = at(2027, 1, 1, 0, 30)
        // 12月31日不是昨天（跨年仍隔一天 = 昨天），12月30日更早。
        assertEquals("昨天", RelativeTime.relativeTime(at(2026, 12, 31, 10, 0), now))
        assertEquals("12月30日", RelativeTime.relativeTime(at(2026, 12, 30, 23, 0), now))
    }
}
