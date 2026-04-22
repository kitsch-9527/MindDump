package com.example.minddump.app.navigation

/**
 * Primary quick-capture route (new note by trace id).
 * Legacy [ROUTE_FLASH_NOTE] remains as an alias in [AppNavHost].
 */
const val ROUTE_CAPTURE = "capture/{source}/{traceId}"

fun buildCaptureRoute(source: String, traceId: String): String =
    "capture/$source/$traceId"
