package com.minddump.app.web

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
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
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.minddump.app.permission.PermissionRequestHost
import java.io.File

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MindDumpWebView(
    bridge: MindDumpWebBridge,
    initialHash: String = "#/home",
    /** 悬浮宿主（CaptureHostActivity）：SPA 内浮层先关，随后直接退出宿主（不回 SPA history）。 */
    onHostExit: (() -> Unit)? = null,
    /** WebView 背景透明：宿主卡片先显骨架，SPA 首帧自绘背景后再覆盖（避免深色主题白闪）。 */
    transparentBackground: Boolean = false,
    /** 通道创建回调（宿主 HUD 订阅 channel.ready 判定 SPA 接管；主界面不传）。 */
    onChannelCreated: ((MindDumpWebBridge.WebChannel) -> Unit)? = null,
) {
    val initialHashSuffix = initialHash.trimStart().let { h -> if (h.startsWith("#")) h else "#$h" }
    val installState by bridge.modelInstallState.collectAsState()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    /** 当前系统选择器的去向：桥 pickMedia（相册）或 WebChromeClient 文件选择。 */
    var pickerTarget by remember { mutableStateOf(PickerTarget.NONE) }
    // pickMedia(source=camera) 的挂起标记（复用 takeCameraLauncher，结果走 mediaPicked）
    var pendingMediaPickCamera by remember { mutableStateOf(false) }
    var cameraOutputUri by remember { mutableStateOf<Uri?>(null) }
    var cameraOutputFile by remember { mutableStateOf<File?>(null) }
    // 系统选择器返回时部分 ROM 会向宿主补发一次 back，导致 SPA 路由退一级；
    // 选择器打开期间 + 返回后的短暂窗口内抑制 BackHandler。
    var pickerBackSuppressUntil by remember { mutableStateOf(0L) }
    val activity = LocalContext.current as ComponentActivity

    // 多宿主通道（MindDumpWebBridge.WebChannel）：本 WebView 的 rpc 回发/事件投递/launcher 闭包
    // 全部隔离在本通道；MainActivity 与悬浮宿主并存时互不串台。
    val channel = remember { bridge.createChannel().also { onChannelCreated?.invoke(it) } }
    // 宿主前台门控：trigger/voice*/volumeSession 只投前台通道（后台 SPA 不抢触发）。
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, channel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> channel.resumed = true
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> channel.resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 权限运行时申请（06 号计划 A4）：ActivityResult 留在 Composable，Bridge 只持有 host。
    val permissionHost = remember(activity) {
        PermissionRequestHost(activity, bridge.runtimePermissionHistory)
    }
    val requestPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> permissionHost.onResult(granted) }

    DisposableEffect(permissionHost, channel) {
        permissionHost.bind { permission -> requestPermissionLauncher.launch(permission) }
        channel.permissionHost = permissionHost
        onDispose {
            permissionHost.dispose()
            if (channel.permissionHost === permissionHost) channel.permissionHost = null
        }
    }

    fun discardPendingCameraOutput() {
        cameraOutputFile?.delete()
        cameraOutputUri = null
        cameraOutputFile = null
    }

    fun markPickerLaunch() {
        pickerBackSuppressUntil = SystemClock.uptimeMillis() + PICKER_BACK_SUPPRESS_MAX_MS
    }

    fun markPickerReturn() {
        pickerBackSuppressUntil = SystemClock.uptimeMillis() + PICKER_BACK_SUPPRESS_RETURN_MS
    }

    /** 选择结果统一分发：系统照片选择器与文档选择器共用。 */
    fun deliverPickedUris(uris: List<Uri>) {
        markPickerReturn()
        val target = pickerTarget
        pickerTarget = PickerTarget.NONE
        when (target) {
            PickerTarget.BRIDGE_GALLERY -> {
                // 空列表也要回传：SPA 需要知道用户取消，避免留下预创建的“图片”草稿胶囊
                bridge.emitMediaPicked(uris.map { it.toString() })
            }
            PickerTarget.FILE_CHOOSER -> {
                filePathCallback?.onReceiveValue(
                    if (uris.isNotEmpty()) uris.toTypedArray() else null,
                )
                filePathCallback = null
            }
            PickerTarget.NONE -> Unit
        }
    }

    val showOverlay = installState is ModelInstallState.Installing ||
        installState is ModelInstallState.Failed

    // 相册：系统照片选择器（Android Photo Picker；旧系统由 ActivityResult 自动回落）。
    // 这是“原生相册”体验的唯一入口；不要再用 GetMultipleContents 承载图片。
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.PickMultipleVisualMedia() },
    ) { uris: List<Uri> -> deliverPickedUris(uris) }

    // 文档/任意文件：保留文档选择器（vditor 的 <input type=file> 非图片场景）。
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.GetMultipleContents() },
    ) { uris: List<Uri> -> deliverPickedUris(uris) }

    val takeCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = cameraOutputUri
        val file = cameraOutputFile
        val wasBridgePick = pendingMediaPickCamera
        pendingMediaPickCamera = false
        if (wasBridgePick) {
            // 桥 pickMedia(source=camera) 路径：拍照/取消都必须回传，SPA 才能清掉挂起态
            if (success && uri != null && file?.exists() == true) {
                bridge.emitMediaPicked(listOf(uri.toString()))
            } else {
                bridge.emitMediaPicked(emptyList())
            }
        } else if (success && uri != null && file?.exists() == true) {
            filePathCallback?.onReceiveValue(arrayOf(uri))
            filePathCallback = null
        } else {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = null
        }
        cameraOutputUri = null
        cameraOutputFile = null
        markPickerReturn()
    }

    BackHandler {
        if (SystemClock.uptimeMillis() < pickerBackSuppressUntil) {
            // 系统照片/相机选择器返回时部分 ROM 会补发一次 back，吞掉避免 SPA 路由退一级
            Log.d("MindDumpWebView", "BackHandler suppressed after picker")
            return@BackHandler
        }
        val wv = webView
        Log.d("MindDumpWebView", "BackHandler triggered, webView=null? ${wv == null}")
        if (wv == null) {
            activity.finish()
            return@BackHandler
        }
        // 返回优先级：先关 SPA 内浮层（图片查看器/图片列表/确认弹层），再走 hash 路由，最后才退出。
        // 修复：PhotoSwipe 打开时按返回曾直接 finish() 回到桌面。
        wv.evaluateJavascript(
            """(function(){
                try { if (window.__mdHandleBack) { var r = window.__mdHandleBack(); if (r) return r; } } catch (e) {}
                var h=location.hash;if(h&&h!=='#/home'&&h!=='#/'){window.history.back();return'back'}return'home'
            })()""",
        ) { result ->
            Log.d("MindDumpWebView", "BackHandler callback result=$result")
            val normalized = result?.trim('"')?.trim('\'')
            if (onHostExit != null) {
                // 悬浮宿主：宿主初始即 /capture、无 history 可退；浮层已关（"overlay"）则留在窗内，否则关窗。
                if (normalized != "overlay") onHostExit()
            } else if (result == null || normalized == "home") {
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
                    // 远程调试仅 Debug 构建（release 关闭，避免开销与攻击面）
                    val debuggable = (ctx.applicationInfo.flags and
                        android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                    if (debuggable) {
                        android.webkit.WebView.setWebContentsDebuggingEnabled(true)
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    if (transparentBackground) {
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    }
                    // 按通道注入 JS 句柄：rpc 响应回发到本通道（双 WebView 并存时 id 不串台）
                    addJavascriptInterface(bridge.javascriptHandle(channel), "__mdBridge")

                    // Bridge v2：事件经 window.__mdEvent 分发（桥按作用域广播到各通道）；rpc 回填经 window.__mdBridgeResult
                    channel.evaluateJs = { script ->
                        post { evaluateJavascript(script, null) }
                    }
                    // α2：pickMedia rpc → 系统照片选择器（原生相册），结果转 mediaPicked 事件
                    channel.mediaPicker = {
                        pickerTarget = PickerTarget.BRIDGE_GALLERY
                        try {
                            markPickerLaunch()
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        } catch (e: Exception) {
                            pickerTarget = PickerTarget.NONE
                            pickerBackSuppressUntil = 0L
                            Log.e("MindDumpWebView", "photo picker launch failed", e)
                            // 回传空结果，避免 SPA 的 pickMedia 挂起态永远不结束
                            bridge.emitMediaPicked(emptyList())
                        }
                    }
                    // pickMedia(source=camera) → 系统相机（FileProvider 输出），结果走 mediaPicked
                    channel.mediaPickerCamera = {
                        discardPendingCameraOutput()
                        pendingMediaPickCamera = true
                        try {
                            markPickerLaunch()
                            val dir = File(activity.cacheDir, "capture_camera").apply { mkdirs() }
                            pruneStaleTempFiles(dir)
                            val file = File(dir, "IMG_${System.currentTimeMillis()}.jpg").apply { createNewFile() }
                            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
                            cameraOutputUri = uri
                            cameraOutputFile = file
                            takeCameraLauncher.launch(uri)
                        } catch (e: Exception) {
                            pendingMediaPickCamera = false
                            pickerBackSuppressUntil = 0L
                            Log.e("MindDumpWebView", "camera launch failed", e)
                            bridge.emitMediaPicked(emptyList())
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        // SPA console → logcat 显式转发：setWebContentsDebuggingEnabled 关闭后
                        // （release）Chromium 不再自动吐 [INFO:CONSOLE] 行，perf 打点（如
                        // vditor_ready）依赖此通道，两构建均需可用。
                        override fun onConsoleMessage(message: android.webkit.ConsoleMessage?): Boolean {
                            Log.i(
                                "MindDumpWebConsole",
                                "[SPA] ${message?.message()} (line=${message?.lineNumber()})",
                            )
                            return true
                        }

                        override fun onShowFileChooser(
                            view: WebView?,
                            callback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?,
                        ): Boolean {
                            filePathCallback?.onReceiveValue(null)
                            filePathCallback = callback
                            val acceptTypes = fileChooserParams?.getAcceptTypes()
                                ?.filter { it.isNotBlank() }
                                .orEmpty()
                            val mimeType = acceptTypes.firstOrNull() ?: "*/*"
                            val imageOnly = acceptTypes.isNotEmpty() &&
                                acceptTypes.all { it.startsWith("image/") }

                            // 图片型文件选择统一走系统照片选择器；其他类型保留文档选择器
                            fun launchPicker() {
                                pickerTarget = PickerTarget.FILE_CHOOSER
                                try {
                                    markPickerLaunch()
                                    if (imageOnly) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                                            ),
                                        )
                                    } else {
                                        documentPickerLauncher.launch(mimeType)
                                    }
                                } catch (e: Exception) {
                                    pickerTarget = PickerTarget.NONE
                                    pickerBackSuppressUntil = 0L
                                    Log.e("MindDumpWebView", "file picker launch failed", e)
                                    filePathCallback?.onReceiveValue(null)
                                    filePathCallback = null
                                }
                            }

                            if (fileChooserParams?.isCaptureEnabled == true) {
                                // 相机权限缺失时回退选择器（06 号计划 A6），不直接启动相机。
                                if (ContextCompat.checkSelfPermission(
                                        activity,
                                        Manifest.permission.CAMERA,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    launchPicker()
                                    return true
                                }
                                // Direct camera capture via TakePicture
                                return try {
                                    if (!activity.packageManager.hasSystemFeature(
                                            PackageManager.FEATURE_CAMERA_ANY,
                                        )
                                    ) throw Exception("no camera")
                                    discardPendingCameraOutput()
                                    val dir = File(activity.cacheDir, "webview_camera")
                                        .apply { mkdirs() }
                                    pruneStaleTempFiles(dir)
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
                                    markPickerLaunch()
                                    takeCameraLauncher.launch(uri)
                                    true
                                } catch (_: Exception) {
                                    // Fallback to picker
                                    launchPicker()
                                    true
                                }
                            }
                            launchPicker()
                            return true
                        }
                    }

                    // /media/ → filesDir 私有媒体（附件/录音），解决 SPA 从 https 源加载时
                    // file:// 图片被 WebView 拦截的问题（TA-19，M-M4 前 P0）。
                    // 双 root（波形条设计稿 §5）：attachments/ 优先，voice_captures/ 兜底
                    // （录音 WAV 供 SPA 快速渲染路径取用；主链路播放走原生 MediaPlayer）。
                    val mediaPathHandler = object : WebViewAssetLoader.PathHandler {
                        private val roots = listOf(
                            java.io.File(ctx.filesDir, "attachments").canonicalFile,
                            java.io.File(ctx.filesDir, "voice_captures").canonicalFile,
                        )

                        private fun mimeOf(ext: String): String = when (ext) {
                            "png" -> "image/png"
                            "webp" -> "image/webp"
                            "gif" -> "image/gif"
                            "jpg", "jpeg" -> "image/jpeg"
                            "heic" -> "image/heic"
                            "heif" -> "image/heif"
                            "avif" -> "image/avif"
                            "mp4" -> "video/mp4"
                            "webm" -> "video/webm"
                            "wav" -> "audio/wav"
                            "mp3" -> "audio/mpeg"
                            "pdf" -> "application/pdf"
                            else -> "application/octet-stream"
                        }

                        override fun handle(path: String): WebResourceResponse? {
                            val rel = java.net.URLDecoder.decode(path, "UTF-8")
                            for (root in roots) {
                                val target = java.io.File(root, rel).canonicalFile
                                // 越界防护逐 root 保留；未命中试下一 root
                                if (!target.path.startsWith(root.path + java.io.File.separator)) continue
                                if (!target.isFile) continue
                                return WebResourceResponse(
                                    mimeOf(target.extension.lowercase()),
                                    null,
                                    java.io.FileInputStream(target),
                                )
                            }
                            return null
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
                    CaptureHostPerf.mark("webview_created")
                    webView = this
                }
            },
            onRelease = { wv ->
                // 先摘掉通道钩子再销毁：避免桥向已销毁 WebView evaluate；顺带修复组合销毁不回收的泄漏
                channel.evaluateJs = null
                channel.mediaPicker = null
                channel.mediaPickerCamera = null
                bridge.removeChannel(channel)
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
                webView = null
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

/** 系统选择器去向：桥 pickMedia（相册）或 WebChromeClient 文件选择。 */
private enum class PickerTarget { NONE, BRIDGE_GALLERY, FILE_CHOOSER }

/** 选择器打开期间的最长 back 抑制窗口（防止结果永不返回时永久禁用返回）。 */
private const val PICKER_BACK_SUPPRESS_MAX_MS = 120_000L

/** 选择器返回后的 back 抑制窗口（覆盖 ROM 补发的返回事件）。 */
private const val PICKER_BACK_SUPPRESS_RETURN_MS = 800L

/** 清理相机临时目录中超过 24h 的残留文件（照片已被附件库拷贝后即可回收）。 */
private fun pruneStaleTempFiles(dir: File, maxAgeMs: Long = 24 * 60 * 60 * 1000L) {
    val cutoff = System.currentTimeMillis() - maxAgeMs
    runCatching {
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }
}
