package com.minddump.core.data

import java.util.Calendar

/**
 * 相对时间片（24 号 §3.3 派生表 / §4.1）：最近药丸右上角的时间标注。
 *
 * 档位：<5min 刚刚 / <60min n分钟前 / 当天 HH:mm / 昨天 / M月d日。
 * 纯函数（now 由调用方注入），JVM 单测锁定边界（RelativeTimeTest）。
 */
object RelativeTime {

    private const val MINUTE_MS = 60_000L
    private const val JUST_NOW_MAX_MS = 5 * MINUTE_MS
    private const val MINUTES_AGO_MAX_MS = 60 * MINUTE_MS

    fun relativeTime(epochMs: Long, nowMs: Long): String {
        val delta = nowMs - epochMs
        if (delta < JUST_NOW_MAX_MS) return "刚刚" // 含未来时间（时钟回拨兜底）
        if (delta < MINUTES_AGO_MAX_MS) return "${delta / MINUTE_MS}分钟前"
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val now = Calendar.getInstance().apply { timeInMillis = nowMs }
        if (isSameDay(cal, now)) return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        if (isYesterday(cal, now)) return "昨天"
        return "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日"
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    private fun isYesterday(a: Calendar, b: Calendar): Boolean {
        val yesterday = (b.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        return isSameDay(a, yesterday)
    }
}
