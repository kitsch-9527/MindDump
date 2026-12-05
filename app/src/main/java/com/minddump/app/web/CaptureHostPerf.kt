package com.minddump.app.web

import android.os.SystemClock
import android.util.Log

/**
 * 快速录入端到端打点（06 号 §4 / 显示速度优化）：
 * 零点 = 无障碍服务手势触发时刻（经 intent extra `extra_trigger_event_uptime_ms` 传入，
 * 进程内 uptime 可比）。宿主各阶段 [mark] 汇聚为 `sinceTriggerMs`，用于量化
 * trigger → onCreate → 开麦 → WebView 创建 → SPA webReady 的链路耗时。
 *
 * 非触发路径（FAB/磁贴/普通打开）traceId 为 null，[mark] 静默 no-op——
 * MainActivity 的 WebView/握手不会被误标。宿主 onDestroy 调 [end] 复位。
 */
object CaptureHostPerf {
    private const val TAG = "CapturePerf"

    @Volatile
    private var traceId: String? = null

    @Volatile
    private var triggerUptimeMs: Long = 0L

    /** 宿主会话开始：记录零点（非音量键触发传 null 零点，仅复位）。 */
    fun begin(id: String?, eventUptimeMs: Long) {
        traceId = id
        triggerUptimeMs = eventUptimeMs
    }

    /** 宿主会话结束：复位，避免后续无关 WebView 创建/握手被误标。 */
    fun end() {
        traceId = null
        triggerUptimeMs = 0L
    }

    /** 打一个阶段点：`sinceTriggerMs` 相对手势触发零点；未 begin（-1）表示无会话。 */
    fun mark(stage: String) {
        val id = traceId ?: return
        val since = if (triggerUptimeMs > 0L) SystemClock.uptimeMillis() - triggerUptimeMs else -1L
        Log.i(TAG, "stage=$stage traceId=$id sinceTriggerMs=$since")
    }
}
