package com.minddump.core.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 触觉唯一收口（15 号 §7 触觉规格 / ⑧ 代码接入）：
 * 全部 UI 触觉（泡出现/保存成功/浮层吸附/滑动露出/把手唤醒）只经 [Haptics]；
 * 音量键手势 FSM 的四级触觉不在此列（`trigger.domain.VolumeHaptic`，P1 已实现，冻结）。
 */
enum class HapticEvent {
    /** 泡出现（展开）＝ 轻震。 */
    BUBBLE_SHOW,

    /** 保存成功 pattern（泡长出迷你胶囊两段动效同步）。 */
    SAVE_SUCCESS,

    /** 浮层分段吸附（peek/half）＝ 轻震。 */
    PANEL_SNAP,

    /** 滑动露出操作吸附阈值 ＝ 微震。 */
    SWIPE_REVEAL,

    /** 把手唤醒浮层 ＝ 轻震（与 R-M05-3 一致）。 */
    HANDLE_WAKE,

    /** 待办勾掉轻震（23 号 §5.2：8ms 微震）。 */
    TODO_TOGGLE,

    /** 危险操作确认（彻底删除等）。 */
    DANGER_CONFIRM,
}

/** 触觉执行入口；Context 可为 Activity / Service 任意持有方。 */
class Haptics(private val context: Context) {
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun perform(event: HapticEvent) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            when (event) {
                HapticEvent.BUBBLE_SHOW,
                HapticEvent.PANEL_SNAP,
                HapticEvent.HANDLE_WAKE,
                -> v.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))

                HapticEvent.SAVE_SUCCESS ->
                    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 30, 60, 40), -1))

                HapticEvent.SWIPE_REVEAL ->
                    v.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))

                HapticEvent.TODO_TOGGLE ->
                    v.vibrate(VibrationEffect.createOneShot(8, VibrationEffect.DEFAULT_AMPLITUDE))

                HapticEvent.DANGER_CONFIRM ->
                    v.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
