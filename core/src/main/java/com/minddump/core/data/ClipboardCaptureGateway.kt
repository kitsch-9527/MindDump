package com.minddump.core.data

/**
 * 剪贴板一键落笔记的读取网关（24 号 §4.1，α 主权）。
 *
 * W6 语义约定：Android 10+ 只允许焦点应用/默认输入法读取剪贴板；侧栏面板窗口
 * （FLAG_NOT_FOCUSABLE）读不到内容时**不静默失败**——[lastReadFailedByPolicy] 区分
 * 「真为空」（空态 toast）与「无权读」（驱动降级唤起快速输入宿主，焦点窗口内预填）。
 *
 * 纯 Kotlin 构造：剪贴板原始读取以 [readRaw] 接缝注入（生产 = ClipboardManager 包装，
 * 测试 = fake），JVM 单测锁定三态（ClipboardCaptureGatewayTest）。
 */
class ClipboardCaptureGateway(
    private val readRaw: () -> String?,
    /** 调用方按窗口形态判定：Android 10+ 非焦点窗口恒 true（无直读权）。 */
    private val isRestrictedEnvironment: () -> Boolean,
) {

    /** 最近一次读取是否被系统策略拦截（每次 [readText] 复位）。 */
    private var policyFailed = false

    fun lastReadFailedByPolicy(): Boolean = policyFailed

    /**
     * 读取剪贴板文本（try/catch 全吞）：返回去首尾空白后的文本；空白/失败返回 null。
     * 抛异常（部分 OEM 受限形态）与「受限环境 + 空」均标记 policy；非受限的空 = 真为空。
     */
    fun readText(): String? = try {
        val raw = readRaw()
        val text = raw?.trim()?.takeIf { it.isNotEmpty() }
        if (text != null) {
            policyFailed = false
            text
        } else {
            policyFailed = isRestrictedEnvironment()
            null
        }
    } catch (t: Throwable) {
        policyFailed = true
        null
    }
}
