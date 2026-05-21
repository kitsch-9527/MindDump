package com.minddump.app.util

fun waitForCondition(
    condition: () -> Boolean,
    timeoutMs: Long = 5000,
    pollMs: Long = 100
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (condition()) return
        Thread.sleep(pollMs)
    }
    throw AssertionError("Timed out waiting for condition")
}
