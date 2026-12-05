package com.minddump.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * DB v24 基线（19 号文档）：
 * - 删除 `syncStatus`（同步模块已删，未来重立项走 `extensions` JSON）；
 * - 新增 `relatedCapsuleId`（会议 ↔ 行动项待办互链）；
 * - 新增 `extensions`（前向兼容 JSON，Phase 2 期间 schema 冻结，新需求先落 JSON）。
 * - `capsuleType` 值域切换为颜色语义（RED/ORANGE/YELLOW/GREEN/BLUE）；
 *   旧 FLASH/IMPORTANT/INSPIRATION/CHAT/TODO 值域废弃（老数据不迁移，无需值映射）。
 */
@Entity(
    tableName = "flash_capsules",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["deletedAt"]),
        Index(value = ["relatedCapsuleId"]),
    ],
)
data class FlashCapsuleEntity(
    @PrimaryKey val id: String,
    val content: String,
    /** One of [CapsuleTypeValues]. */
    val capsuleType: String,
    /** One of [InputMethodValues]. */
    val inputMethod: String,
    /** Entry / trigger trace; DB column remains `source`. */
    @ColumnInfo(name = "source") val triggerSource: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    /** One of [ContentModeValues]. */
    val contentMode: String,
    /** Absolute path to a local WAV recording, if any. */
    val voiceRecordingPath: String? = null,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    /** JSON array string; DB column `tags`. */
    @ColumnInfo(name = "tags") val tags: String? = null,
    /** Obsidian `Source:` line payload. */
    val attributionSource: String? = null,
    /** 互链胶囊 id（会议总结 → 行动项待办），索引列。 */
    val relatedCapsuleId: String? = null,
    /** 前向兼容 JSON 对象（默认 NULL；schema 冻结期承接新字段）。 */
    val extensions: String? = null,
)

object CapsuleTypeValues {
    /** List filter: show all capsule types. */
    const val ALL = "ALL"

    const val RED = "RED"
    const val ORANGE = "ORANGE"
    const val YELLOW = "YELLOW"
    const val GREEN = "GREEN"
    const val BLUE = "BLUE"
}

object InputMethodValues {
    const val VOICE = "voice"
    const val MANUAL = "manual"
    const val MIXED = "mixed"
}

object ContentModeValues {
    const val NOTE = "NOTE"
    const val TODO = "TODO"
}

/** `flash_capsules.source` 列的值域常量（触发来源各入口自写字符串，这里收口共用值）。 */
object TriggerSourceValues {
    /** 侧边栏 ✂ 一键截图落新随手记（27 号 Q20）。 */
    const val SIDEBAR_SCREENSHOT = "sidebar_screenshot"
}

/**
 * 全文搜索表（19 号 T8）。
 *
 * 与 19 号文档的差异：`flash_capsules` 主键是 String UUID，而 Room 的
 * `@Fts4(contentEntity=…)` 要求 content 表是 INTEGER 主键（rowid 别名），
 * 因此这里采用独立 FTS 表（capsuleId + content 两列），由
 * [MindDumpDatabase] 的 SQLite 触发器（onCreate / 迁移路径均建立）跟随
 * `flash_capsules` 增删改自动维护，避免 Repository 各写入路径手工同步导致漂移。
 * 搜索入口隔离在 [FlashCapsuleDao.searchCapsuleIdsByFts]（FTS 优先、LIKE 回落）。
 */
@Fts4
@Entity(tableName = "capsule_fts")
data class CapsuleFtsEntity(
    val capsuleId: String,
    val content: String,
)
