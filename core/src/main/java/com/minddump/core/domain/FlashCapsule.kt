package com.minddump.core.domain

/**
 * Domain model for a flash capsule (local-first; string PK aligns with Jot block id).
 * DB v24 基线：`syncStatus` 已随同步模块删除；新增 `relatedCapsuleId` / `extensions`（19 号 T1）。
 * `capsuleType` 为颜色语义值（[com.minddump.core.data.local.CapsuleTypeValues]：
 * RED/ORANGE/YELLOW/GREEN/BLUE），旧语义枚举值域废弃。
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
    val contentMode: String,
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    /** JSON array string (`tags` column). */
    val tags: String? = null,
    val attributionSource: String? = null,
    /** 互链胶囊 id（会议总结 ↔ 行动项待办）。 */
    val relatedCapsuleId: String? = null,
    /** 前向兼容 JSON 对象（schema 冻结期承接新字段）。 */
    val extensions: String? = null,
)
