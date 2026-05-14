package com.minddump.app.web

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MindDumpWebView(
    bridge: MindDumpWebBridge,
    initialHash: String = "#/home",
) {
    val installState by bridge.modelInstallState.collectAsState()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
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
                    settings.allowFileAccess = true
                    settings.allowContentAccess = true
                    addJavascriptInterface(bridge, "__mdBridge")

                    bridge.eventDispatcher = { event, payload ->
                        post {
                            evaluateJavascript(
                                "Native.emit('$event', $payload)",
                                null,
                            )
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onShowFileChooser(
                            view: WebView?,
                            callback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?,
                        ): Boolean {
                            filePathCallback?.onReceiveValue(null)
                            filePathCallback = callback
                            val mimeType = fileChooserParams?.getAcceptTypes()
                                ?.firstOrNull { it.isNotBlank() }
                                ?: "*/*"
                            filePickerLauncher.launch(mimeType)
                            return true
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                        }
                    }

                    loadUrl("file:///android_asset/web/index.html")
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
