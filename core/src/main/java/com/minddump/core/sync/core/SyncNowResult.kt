package com.minddump.core.sync.core

/**
 * Result of an FNS sync operation.
 */
sealed class SyncNowResult {
    data object Success : SyncNowResult()
    data class Failure(val message: String) : SyncNowResult()
}
