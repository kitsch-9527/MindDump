package com.minddump.service

import android.os.Build

/**
 * 精确闹钟策略（06 号计划 A7）。
 *
 * Android 12+ 在 `canScheduleExactAlarms()=false` 时，`setExact*`/`setAlarmClock`
 * 都会抛 SecurityException；此时必须退化为非精确闹钟。
 */
enum class AlarmStrategy {
    EXACT,
    INEXACT_WINDOW,
}

object ExactAlarmPolicy {

    fun choose(apiLevel: Int, canScheduleExact: Boolean): AlarmStrategy =
        if (apiLevel < Build.VERSION_CODES.S || canScheduleExact) {
            AlarmStrategy.EXACT
        } else {
            AlarmStrategy.INEXACT_WINDOW
        }
}
