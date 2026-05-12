package com.minddump.app.web

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MindDumpWebView(
    bridge: MindDumpWebBridge,
    initialHash: String = "#/home",
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    val activity = LocalContext.current as ComponentActivity

    BackHandler {
        val wv = webView
        Log.d("MindDumpWebView", "BackHandler triggered, webView=null? ${wv == null}")
        if (wv == null) {
            activity.finish()
            return@BackHandler
        }
        wv.evaluateJavascript(
            """(function(){var h=location.hash;if(h&&h!=='#/home'&&h!=='#/'){window.history.back();return'back'}return'home'})()""",
        ) { result ->
            Log.d("MindDumpWebView", "BackHandler callback result=$result")
            if (result == null || result.trim('"').trim('\'') == "home") {
                activity.finish()
            }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
                    android.webkit.WebView.setWebContentsDebuggingEnabled(true)
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = true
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

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        // NOTE: mount() in bundle.js already defaults to /home when no hash is present.
                        // DO NOT set hash here — it can cause a second page navigation that
                        // clears the DOM and shows a stale white page with "#/home" as text.
                    }
                }

                loadUrl("file:///android_asset/web/index.html")
                webView = this
            }
        },
    )
}
