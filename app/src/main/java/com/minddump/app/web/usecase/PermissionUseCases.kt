package com.minddump.app.web.usecase

import com.minddump.service.settings.AccessibilityStatusChecker
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Use-cases for checking and requesting Android permissions.
 *
 * Methods are synchronous (not suspend) since permission checks are fast
 * and used directly from @JavascriptInterface methods.
 */
@Singleton
class PermissionUseCases @Inject constructor(
    private val accessibilityStatusChecker: AccessibilityStatusChecker,
) {

    /**
     * Checks whether the accessibility service is enabled.
     * Returns the result as a JSON-compatible string ("true" or "false").
     */
    fun checkAccessibilityService(): String {
        return try {
            accessibilityStatusChecker.isServiceEnabled().toString()
        } catch (e: Exception) {
            "false"
        }
    }
}
