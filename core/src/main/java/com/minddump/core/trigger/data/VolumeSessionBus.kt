package com.minddump.core.trigger.data

import com.minddump.core.trigger.domain.VolumeGestureEvent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 音量键录入会话总线（06 号文档 §4.3）：手势状态机（服务）与录入 UI（浮层/SPA）之间的唯一协调点。
 * replay 缓冲用于覆盖「事件先于 UI 订阅」的窗口（如 KeyUp 早于浮层挂载 → 纯编辑态）。
 */
object VolumeSessionBus {
    private val _events = MutableSharedFlow<VolumeGestureEvent>(
        replay = 8,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<VolumeGestureEvent> = _events.asSharedFlow()

    fun publish(event: VolumeGestureEvent) {
        _events.tryEmit(event)
    }
}
