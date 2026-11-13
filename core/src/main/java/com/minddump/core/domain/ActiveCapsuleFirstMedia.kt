package com.minddump.core.domain

/** 活跃胶囊的首图（DB v24：无远端字段，仅本地 URI）。 */
data class ActiveCapsuleFirstMedia(
    val uri: String,
)
