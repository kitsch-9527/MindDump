package com.minddump.service.overlay.sidebar

/**
 * 剪贴板一键落笔规则层（27 号 Q15 / 定案稿 Q12）：
 * - 纯文本（text/plain）才落笔；空剪贴板或 MIME 非纯文本 → null（调用方 toast 空态文案）；
 * - 正文一字不差、不截断，仅 [MAX_CHARS] 防极端上限；
 * - ring 激活期（[RING_DEBOUNCE_MS]）内二击忽略——双击不产重复胶囊；不做内容级去重。
 * 纯逻辑：MIME 判定由 Gateway（Android 剪贴板 API）以布尔入参传入。
 */
object ClipboardCaptureRules {

    /** 防极端上限（定案稿 Q15：仅防极端，非业务截断）。 */
    const val MAX_CHARS = 10_000

    /** 剪贴板钮青 ring 激活时长 = 二击防抖窗口（Q12 ≈900ms）。 */
    const val RING_DEBOUNCE_MS = 900L

    /** 放行返回落笔文本（一字不差，不做 trim）；null = 空态/非纯文本（toast「剪贴板里没有可保存的文字」）。 */
    fun sanitize(isPlainText: Boolean, text: String?): String? {
        if (!isPlainText) return null
        if (text.isNullOrEmpty() || text.isBlank()) return null
        return if (text.length > MAX_CHARS) text.take(MAX_CHARS) else text
    }

    /** ring 激活期内再点 = 忽略（双击防重）。[lastAcceptAtMs] = 上次放行时刻，null = 首击放行。 */
    fun shouldIgnoreRepeatClick(lastAcceptAtMs: Long?, nowMs: Long): Boolean {
        if (lastAcceptAtMs == null) return false
        return nowMs - lastAcceptAtMs < RING_DEBOUNCE_MS
    }
}
