package com.minddump.service.overlay.sidebar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 截图确认卡状态机（27 号 §3.3 / Q20）：✂ 截屏 → 确认卡（图注输入）→ 确认后药丸落位——
 * 「输入后新增笔记」的呈现顺序；数据层截图成功即落库（图注二次写 extensions），
 * 面板随时可关不丢图（关面板 = 自动确认）。
 *
 * 不变式：
 * - Confirming 同屏至多 1 张；重复 ✂ 先自动确认前卡（有已存图注则用图注，否则回退文案）；
 * - [commitCurrent] 幂等：Idle 时返回 null。
 * 纯逻辑，无 Android 依赖（回退文案由构造注入，资源解析在调用方）。
 */
class ScreenshotConfirmState(
    private val fallbackPillText: String,
) {
    sealed interface State {
        data object Idle : State
        data class Confirming(
            val capsuleId: String,
            val mediaId: Long,
            val caption: String? = null,
        ) : State
    }

    /** 落位结果（UI 据此把确认卡收为药丸并 flash）。 */
    data class Committed(val capsuleId: String, val pillText: String)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** ✂ 截屏落库成功：进入确认卡态；返回被自动确认的前卡（同屏至多一张），无前卡为 null。 */
    fun onShotCaptured(capsuleId: String, mediaId: Long): Committed? {
        val prior = commitCurrent()
        _state.value = State.Confirming(capsuleId = capsuleId, mediaId = mediaId)
        return prior
    }

    /** 图注 ✓/回车（≤50 字截断在 UI 层；空白 = 清除图注）。仅作用于当前确认卡。 */
    fun onCaptionSaved(caption: String?) {
        val current = _state.value as? State.Confirming ?: return
        _state.value = current.copy(caption = caption?.takeIf { it.isNotBlank() })
    }

    /** 卡头收起 / 忽略 / 关面板：确认落位；Idle 时 no-op 返回 null。 */
    fun commitCurrent(): Committed? {
        val current = _state.value as? State.Confirming ?: return null
        _state.value = State.Idle
        return Committed(
            capsuleId = current.capsuleId,
            pillText = current.caption ?: fallbackPillText,
        )
    }
}
