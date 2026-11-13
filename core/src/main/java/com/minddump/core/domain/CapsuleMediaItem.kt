package com.minddump.core.domain

/** DB v24 基线：`remotePath` 已随同步模块删除（19 号 T3），`uri` 为本地 URI。 */
data class CapsuleMediaItem(
    val id: Long,
    val capsuleId: String,
    val uri: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val sizeBytes: Long?,
    val sortOrder: Int,
    val extensions: String? = null,
)
