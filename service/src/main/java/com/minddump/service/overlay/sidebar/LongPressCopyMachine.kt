package com.minddump.service.overlay.sidebar

/**
 * 展开卡「复制全文」钮的双语义状态机（27 号 Q16）：短按 = 复制全文，长按 600ms = 截屏存附件。
 *
 * 交互不变式（定案稿 Q16）：
 * - 按住即起青色进度 ring（0→1，UI 帧驱动 [tick] 重算）+ 轻震一次；
 * - 达阈触发 [onLongPress] 恰好一次（后续 tick/松手不再触发）；
 * - 提前松手 = [onShortPress]（复制全文）；移出钮面（[onLeave]）= 取消，无任何动作；
 * - 触发走定时器语义（阈值判定按注入时钟，不依赖渲染帧——与原生长按检查定时器同款教训）。
 * 纯逻辑：时钟/回调注入，无 Android 依赖。
 */
class LongPressCopyMachine(
    private val nowMs: () -> Long,
    private val onLongPress: () -> Unit,
    private val onShortPress: () -> Unit,
    private val onProgress: (Float) -> Unit,
    private val onPressStartHaptic: () -> Unit,
) {
    private var downAt: Long = 0L
    private var _holding = false
    private var fired = false

    /** 是否处于按住进行中（UI 据此显示钮面常亮与进度环）。 */
    val holding: Boolean get() = _holding

    /** 按下：开始计时，轻震一次，进度归零。 */
    fun onDown() {
        if (_holding) return
        _holding = true
        fired = false
        downAt = nowMs()
        onPressStartHaptic()
        onProgress(0f)
    }

    /** 松手：未达阈 = 短按复制；已达阈（长按已触发）= 无动作。两种情况都结束按住态。 */
    fun onUp() {
        if (!_holding) return
        val wasFired = fired
        reset()
        if (!wasFired) onShortPress()
    }

    /** 指针移出钮面：取消，无任何动作（防误触）。 */
    fun onLeave() {
        if (!_holding) return
        reset()
    }

    /** UI 帧驱动：重算进度并在达阈时触发长按（恰好一次）。 */
    fun tick() {
        if (!_holding || fired) return
        val elapsed = nowMs() - downAt
        val progress = (elapsed.toFloat() / HOLD_THRESHOLD_MS).coerceIn(0f, 1f)
        onProgress(progress)
        if (progress >= 1f) {
            fired = true
            onLongPress()
        }
    }

    private fun reset() {
        _holding = false
        fired = false
        onProgress(0f)
    }

    companion object {
        /** 长按阈值（定案稿 Q16：600ms）。 */
        const val HOLD_THRESHOLD_MS = 600L
    }
}
