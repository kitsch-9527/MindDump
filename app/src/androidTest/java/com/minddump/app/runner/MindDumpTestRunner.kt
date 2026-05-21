package com.minddump.app.runner

import android.app.Instrumentation
import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner

/**
 * Custom test runner that disables InputManagerEventInjectionStrategy
 * for compatibility with Android 14+ (SDK 34+).
 */
class MindDumpTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        // Disable InputManager event injection to avoid
        // NoSuchMethodException on SDK 34+
        System.setProperty("androidx.test.espresso.UseInputManagerEventInjectionStrategy", "false")
        super.onCreate(arguments)
    }
}
