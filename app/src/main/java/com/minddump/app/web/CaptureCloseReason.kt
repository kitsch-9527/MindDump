package com.minddump.app.web

import org.json.JSONObject

/**
 * closeCaptureHost 关窗原因判别位（08 号 T1.1）。
 *
 * SPA 保存成功 → `closeCaptureHost({reason:"saved"})` → 宿主触发 SAVE_SUCCESS 触感；
 * 其余（返回键/点外部/旧调用方无参）→ cancel，静默退场。解析为纯函数便于 JVM 单测。
 */
object CaptureCloseReason {
    const val SAVED = "saved"
    const val CANCEL = "cancel"

    /** params.reason → [SAVED]/[CANCEL]；缺省与未知值一律 CANCEL（向后兼容）。 */
    fun fromParams(params: JSONObject?): String {
        val reason = params?.optString("reason", CANCEL) ?: CANCEL
        return if (reason == SAVED) SAVED else CANCEL
    }
}
