package com.minddump.app.web

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MindDumpWebView(
    bridge: MindDumpWebBridge,
    initialHash: String = "#/home",
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                addJavascriptInterface(bridge, "__mdBridge")

                bridge.eventDispatcher = { event, payload ->
                    post {
                        evaluateJavascript(
                            "Native.emit('$event', $payload)",
                            null,
                        )
                    }
                }

                // Hash must be part of the file URL — `loadUrl("javascript:...#/home")` treats `#`
                // as starting the outer URL fragment and truncates the script.
                val hash =
                    initialHash.trimStart().let { h ->
                        if (h.startsWith("#")) h else "#$h"
                    }
                loadUrl("file:///android_asset/web/index.html$hash")
            }
        },
    )
}
