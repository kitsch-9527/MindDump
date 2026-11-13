package com.minddump.core.data.local

/**
 * 旧悬浮层（service/flashnote，世界 A）使用的语义类型枚举 —— **兼容层**。
 *
 * DB v24（α 团队重构）后持久化值域已切换为 [CapsuleTypeValues] 颜色语义；
 * 本枚举仅供旧浮层在 A4（M02 泡重建）落地前维持编译与运行时语义映射：
 * - [dbValue]：枚举名 → 新颜色值域（入库边界翻译）；
 * - [fromDbValue]：颜色值域 → 枚举名（读出边界翻译）。
 *
 * A4 重建悬浮层时整体删除本文件。
 */
@Deprecated("A4 泡重建后随迁移窗口删除；dbValue 已映射 v24 颜色值域")
enum class CapsuleType(val dbValue: String, val colorArgb: Long) {
    FLASH(CapsuleTypeValues.BLUE, 0xFF0A84FF),
    IMPORTANT(CapsuleTypeValues.RED, 0xFFFF453A),
    INSPIRATION(CapsuleTypeValues.YELLOW, 0xFFFFD60A),
    CHAT(CapsuleTypeValues.GREEN, 0xFF30D158),
    TODO(CapsuleTypeValues.ORANGE, 0xFFFF9F0A),
    ;

    companion object {
        fun isValid(value: String): Boolean = entries.any { it.name == value }

        fun fromName(value: String): CapsuleType? = entries.firstOrNull { it.name == value }

        fun fromDbValue(value: String): CapsuleType? = entries.firstOrNull { it.dbValue == value }
    }
}
