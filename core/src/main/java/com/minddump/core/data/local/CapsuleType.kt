package com.minddump.core.data.local

/**
 * Semantic capsule types. Replaces the old color-based [CapsuleTypeValues].
 * Stored as [name] in the database and transmitted as [name] over JSBridge.
 *
 * Display colors are defined as ARGB hex values for cross-platform consistency.
 * Web: `--md-{lowercase(name)}` CSS variables (see global.css).
 */
enum class CapsuleType(val label: String, val colorArgb: Long) {
    IMPORTANT("重要", 0xFFE74C3C),
    TODO("待办", 0xFFE67E22),
    FLASH("闪念", 0xFF2D6DB5),
    CHAT("聊天", 0xFF00B894),
    INSPIRATION("灵感", 0xFF9B59B6);

    companion object {
        /** List filter sentinel: not a real capsule type. */
        const val ALL = "ALL"

        /** Known capsule-type values (excludes [ALL]). */
        val known = entries.map { it.name }.toSet()

        fun isValid(value: String): Boolean = value in known

        fun fromValue(value: String): CapsuleType? = entries.find { it.name == value }
    }
}
