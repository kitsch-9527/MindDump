package com.minddump.core.domain

/**
 * @property capsuleType 核心层语义值，参见 [CapsuleType] 枚举：
 *   `FLASH` / `IMPORTANT` / `TODO` / `CHAT` / `INSPIRATION`。
 *   Web 端传颜色名（RED/ORANGE/YELLOW/GREEN/BLUE），
 *   由 [MindDumpWebBridge.mapCapsuleType] 在桥接层转换。
 * @property content 用户正文纯文本，**不含附件路径**。
 *   附件通过 [CapsuleMediaItem] 独立管理，同步时由 [JotBlock.attachments] 传递。
 */
data class FlashCapsule(
    val id: String,
    val content: String,
    val capsuleType: String,
    val inputMethod: String,
    val triggerSource: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val syncStatus: String,
    val contentMode: String,
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val tags: String? = null,
    val attributionSource: String? = null,
)
