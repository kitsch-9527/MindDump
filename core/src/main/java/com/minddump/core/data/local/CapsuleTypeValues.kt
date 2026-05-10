package com.minddump.core.data.local

/**
 * Legacy color-based capsule type constants.
 *
 * Superseded by [CapsuleType] semantic names. These aliases map the old color
 * names to the corresponding [CapsuleType] enum names so existing JSBridge and
 * overlay code continues to compile during the migration.
 */
@Deprecated("Use CapsuleType.name directly")
object CapsuleTypeValues {
    const val BLUE = "FLASH"
    const val RED = "IMPORTANT"
    const val YELLOW = "INSPIRATION"
    const val GREEN = "CHAT"
    const val ORANGE = "TODO"
}
