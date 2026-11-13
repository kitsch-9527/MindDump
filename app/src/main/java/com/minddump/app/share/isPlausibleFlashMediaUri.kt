package com.minddump.app.share

import android.net.Uri

/** 宽松校验：可被附件库导入的本地/内容 URI（迁移自主仓同名启发式）。 */
internal fun isPlausibleFlashMediaUri(value: String): Boolean {
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return scheme == "content" || scheme == "file"
}
