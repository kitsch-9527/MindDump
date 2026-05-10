package com.minddump.app.web

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileInputStream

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

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        android.util.Log.d("MindDumpWV", "onPageFinished: $url")
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        super.onReceivedError(view, request, error)
                        android.util.Log.e(
                            "MindDumpWV",
                            "onReceivedError: ${request.url} error=${error.errorCode} ${error.description}",
                        )
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onReceivedError(
                        view: WebView,
                        errorCode: Int,
                        description: String,
                        failingUrl: String,
                    ) {
                        super.onReceivedError(view, errorCode, description, failingUrl)
                        android.util.Log.e("MindDumpWV", "onReceivedError(depr): $failingUrl $errorCode $description")
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        return interceptMdImg(request.url.toString())
                            ?: super.shouldInterceptRequest(view, request)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun shouldInterceptRequest(
                        view: WebView,
                        url: String,
                    ): WebResourceResponse? {
                        return interceptMdImg(url)
                            ?: super.shouldInterceptRequest(view, url)
                    }

                    private fun interceptMdImg(url: String): WebResourceResponse? {
                        if (!url.startsWith("mdimg://")) return null
                        val filePath = url.removePrefix("mdimg://")
                        val file = File(filePath)
                        if (!file.exists()) {
                            android.util.Log.w("MdImgInterceptor", "File not found: $filePath")
                            return null
                        }
                        val mime = when {
                            filePath.endsWith(".jpg") || filePath.endsWith(".jpeg") -> "image/jpeg"
                            filePath.endsWith(".png") -> "image/png"
                            filePath.endsWith(".gif") -> "image/gif"
                            filePath.endsWith(".webp") -> "image/webp"
                            filePath.endsWith(".bmp") -> "image/bmp"
                            else -> "image/*"
                        }
                        android.util.Log.d("MdImgInterceptor", "Serving: $filePath ($mime)")
                        return WebResourceResponse(mime, null, FileInputStream(file))
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                        android.util.Log.d(
                            "MindDumpJS",
                            "[${msg.messageLevel()}] (${msg.sourceId()}:${msg.lineNumber()}) ${msg.message()}",
                        )
                        return super.onConsoleMessage(msg)
                    }
                }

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
