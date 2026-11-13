package com.minddump.app.web

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import java.io.File

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MindDumpWebView(
    bridge: MindDumpWebBridge,
    initialHash: String = "#/home",
) {
    val initialHashSuffix = initialHash.trimStart().let { h -> if (h.startsWith("#")) h else "#$h" }
    val installState by bridge.modelInstallState.collectAsState()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var cameraOutputUri by remember { mutableStateOf<Uri?>(null) }
    var cameraOutputFile by remember { mutableStateOf<File?>(null) }
    val activity = LocalContext.current as ComponentActivity

    val showOverlay = installState is ModelInstallState.Installing ||
        installState is ModelInstallState.Failed

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris: List<Uri> ->
        filePathCallback?.onReceiveValue(
            if (uris.isNotEmpty()) uris.toTypedArray() else null,
        )
        filePathCallback = null
    }

    val takeCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = cameraOutputUri
        val file = cameraOutputFile
        if (success && uri != null && file?.exists() == true) {
            filePathCallback?.onReceiveValue(arrayOf(uri))
        } else {
            filePathCallback?.onReceiveValue(null)
        }
        filePathCallback = null
        cameraOutputUri = null
        cameraOutputFile = null
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        // WebView — always created, loads SPA in background behind overlay
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
                        android.webkit.WebView.setWebContentsDebuggingEnabled(true)
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    addJavascriptInterface(bridge, "__mdBridge")

                    // Bridge v2：事件经 window.__mdEvent 分发；rpc 回填经 window.__mdBridgeResult
                    bridge.onEvaluateJs = { script ->
                        post { evaluateJavascript(script, null) }
                    }
                    bridge.eventDispatcher = { event, payload ->
                        post {
                            evaluateJavascript(
                                "window.__mdEvent && window.__mdEvent(${org.json.JSONObject.quote(event)}, ${org.json.JSONObject.quote(payload)})",
                                null,
                            )
                        }
                    }
                    // α2：pickMedia rpc → 真 ActivityResult（复用下方 filePickerLauncher）
                    bridge.mediaPicker = {
                        filePickerLauncher.launch("*/*") // GetMultipleContents 接收单一 mime 输入；类型由系统选择器承载
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(
                            view: WebView?,
                            callback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?,
                        ): Boolean {
                            filePathCallback?.onReceiveValue(null)
                            filePathCallback = callback
                            if (fileChooserParams?.isCaptureEnabled == true) {
                                // Direct camera capture via TakePicture
                                return try {
                                    if (!activity.packageManager.hasSystemFeature(
                                            PackageManager.FEATURE_CAMERA_ANY,
                                        )
                                    ) throw Exception("no camera")
                                    val dir = File(activity.cacheDir, "webview_camera")
                                        .apply { mkdirs() }
                                    val file = File(
                                        dir,
                                        "IMG_${System.currentTimeMillis()}.jpg",
                                    )
                                    file.createNewFile()
                                    val uri = FileProvider.getUriForFile(
                                        activity,
                                        "${activity.packageName}.fileprovider",
                                        file,
                                    )
                                    cameraOutputUri = uri
                                    cameraOutputFile = file
                                    takeCameraLauncher.launch(uri)
                                    true
                                } catch (_: Exception) {
                                    // Fallback to file picker
                                    val mimeType =
                                        fileChooserParams?.getAcceptTypes()
                                            ?.firstOrNull { it.isNotBlank() }
                                            ?: "*/*"
                                    filePickerLauncher.launch(mimeType)
                                    true
                                }
                            }
                            val mimeType = fileChooserParams?.getAcceptTypes()
                                ?.firstOrNull { it.isNotBlank() }
                                ?: "*/*"
                            filePickerLauncher.launch(mimeType)
                            return true
                        }
                    }

                    // /media/ → filesDir 私有媒体（附件/录音），解决 SPA 从 https 源加载时
                    // file:// 图片被 WebView 拦截的问题（TA-19，M-M4 前 P0）。
                    val mediaPathHandler = object : WebViewAssetLoader.PathHandler {
                        override fun handle(path: String): WebResourceResponse? {
                            val rel = java.net.URLDecoder.decode(path, "UTF-8")
                            val root = java.io.File(ctx.filesDir, "attachments").canonicalFile
                            val target = java.io.File(root, rel).canonicalFile
                            if (!target.path.startsWith(root.path + java.io.File.separator)) return null
                            if (!target.isFile) return null
                            val mime = when (target.extension.lowercase()) {
                                "png" -> "image/png"
                                "webp" -> "image/webp"
                                "gif" -> "image/gif"
                                "jpg", "jpeg" -> "image/jpeg"
                                "mp4" -> "video/mp4"
                                "webm" -> "video/webm"
                                "wav" -> "audio/wav"
                                "mp3" -> "audio/mpeg"
                                "pdf" -> "application/pdf"
                                else -> "application/octet-stream"
                            }
                            return WebResourceResponse(
                                mime,
                                null,
                                java.io.FileInputStream(target),
                            )
                        }
                    }
                    val assetLoader = WebViewAssetLoader.Builder()
                        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                        .addPathHandler("/media/", mediaPathHandler)
                        .build()
                    webViewClient = object : WebViewClient() {
                        // 应用内资产随构建更新，禁用 HTTP 缓存避免旧 index.html/bundle 被复用。
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val requestUrl = request?.url ?: return null
                            val response = assetLoader.shouldInterceptRequest(requestUrl) ?: return null
                            val headers = (response.responseHeaders ?: emptyMap()).toMutableMap()
                            headers["Cache-Control"] = "no-store"
                            response.responseHeaders = headers
                            return response
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                        }
                    }

                    // https 源（appassets.androidplatform.net）保证 fetch/XHR 可用，
                    // Vditor 离线资源（./vditor/**）随之可用。
                    loadUrl("https://appassets.androidplatform.net/assets/web/index.html$initialHashSuffix")
                    webView = this
                }
            },
        )

        // Progress / error overlay on top of WebView
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(),
            exit = fadeOut(animationSpec = tween(500)),
        ) {
            when (val state = installState) {
                is ModelInstallState.Installing -> InstallProgressOverlay(state.progress)
                is ModelInstallState.Failed -> InstallErrorOverlay(state.error, bridge)
                else -> Box(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun InstallProgressOverlay(progress: Float) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A1A)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "MindDump",
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(36.dp))
        // Progress bar track
        Box(
            modifier = Modifier
                .width(200.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF333333)),
        ) {
            // Progress bar fill
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(Color(0xFF5C9EFF))
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "${(progress * 100).toInt()}%",
            color = Color(0xFF888888),
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "正在加载语音模型...",
            color = Color(0xFF666666),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun InstallErrorOverlay(error: String, bridge: MindDumpWebBridge) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A1A))
            .clickable { bridge.skipInstall() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "MindDump",
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(36.dp))
        Text(
            text = "模型加载失败",
            color = Color(0xFFFF4444),
            fontSize = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = error,
            color = Color(0xFF888888),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { bridge.retryInstall() },
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF5C9EFF),
            ),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text("重试", fontSize = 15.sp)
        }
    }
}
