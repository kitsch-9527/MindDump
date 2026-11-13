package com.minddump.core.domain

/** DB v24：媒体不再携带远端路径/同步态（同步模块已删）。 */
data class MediaThumbnail(
    val uri: String,
    val mimeType: String,
)
