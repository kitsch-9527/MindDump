package com.minddump.core.sync

import android.util.Log
import java.util.UUID

/**
 * FNS / manual sync diagnostics.
 *
 * **Logcat (adb)**
 * - Tag: [TAG]
 * - `MindDumpFNS:D` is *tag plus minimum priority* (shows D/I/W/E for this tag), not text inside the message.
 * - Line shape is like `D/MindDumpFNS: sync[xxx]` — text search `MindDumpFNS` or `sync[`.
 * - Verbose: `adb logcat -s MindDumpFNS:V`
 * - Debug and above: `adb logcat -s MindDumpFNS:D`
 *
 * **Android Studio**
 * - Log level **Info** hides **Debug**. Use **Debug** or **Verbose** to see [d] lines; sync breadcrumbs use [i] and show at Info.
 *
 * **Conventions**
 * - Each orchestrated sync uses a short [newSyncRunId] prefix `sync[xxxxxxxx]` on core logs, and
 *   the same id on WebSocket session lines, so transport + push loop can be correlated.
 * - Never log API token, Authorization frame payload, or full note bodies. Use [firstLinePreview]
 *   or lengths/hashes only.
 */
internal object FnsSyncLog {
    const val TAG = "MindDumpFNS"

    /** Correlate orchestrator + WebSocket logs for one sync attempt. */
    fun newSyncRunId(): String = UUID.randomUUID().toString().take(8)

    /** First non-blank line only, single-line truncated — not a substitute for full content logging. */
    fun firstLinePreview(markdown: String, maxChars: Int = 96): String {
        val line = markdown.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val flat = line.replace('\n', ' ').replace('\r', ' ')
        return when {
            flat.isEmpty() -> "<empty>"
            flat.length <= maxChars -> flat
            else -> flat.take(maxChars) + "…"
        }
    }

    fun v(msg: String, tr: Throwable? = null) {
        if (tr != null) Log.v(TAG, msg, tr) else Log.v(TAG, msg)
    }

    fun d(msg: String, tr: Throwable? = null) {
        if (tr != null) Log.d(TAG, msg, tr) else Log.d(TAG, msg)
    }

    fun i(msg: String, tr: Throwable? = null) {
        if (tr != null) Log.i(TAG, msg, tr) else Log.i(TAG, msg)
    }

    fun w(msg: String, tr: Throwable? = null) {
        if (tr != null) Log.w(TAG, msg, tr) else Log.w(TAG, msg)
    }

    fun e(msg: String, tr: Throwable? = null) {
        if (tr != null) Log.e(TAG, msg, tr) else Log.e(TAG, msg)
    }
}
