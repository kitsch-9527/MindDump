package com.minddump.app

import android.app.Application
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.webkit.WebView
import com.minddump.core.data.CapsuleRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class MindDumpApp : Application() {

    private companion object {
        const val TAG = "MindDumpApp"

        /**
         * Chromium 预热延迟。⚠️ 必须 UI 线程创建：实测（ColorOS + SystemWebViewGoogle）
         * 后台 Looper 线程创建 WebView 会抛 "Calling methods on another thread than the
         * UI thread"，且 provider 初始化状态被污染后连主线程的真实创建也一并崩溃。
         * 400ms = 进程启动后主线程空闲窗口，一次性 hitch，不落在触发路径上。
         */
        const val WEBVIEW_WARMUP_DELAY_MS = 400L
    }

    @Inject
    lateinit var capsuleRepository: CapsuleRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webviewWarmed = false

    override fun onCreate() {
        super.onCreate()

        // 25 号 §10：待办投影的存量修复——让 capsule_todo_items 重新等于正文的投影。
        // 幂等，每次启动重跑；只回填不删文本；失败不阻塞启动（下次启动再试）。
        appScope.launch {
            capsuleRepository.repairTodoProjection()
                .onSuccess { report ->
                    Log.i(
                        TAG,
                        "todo_projection_repair scanned=${report.scanned} " +
                            "rewritten=${report.contentRewritten.size} realigned=${report.rowsRealigned.size}",
                    )
                }
                .onFailure { Log.e(TAG, "todo_projection_repair_failed", it) }
        }

        // 快速录入显示速度优化：Chromium 一次性预热（create→destroy，主线程）。首次
        // WebView 创建要映射 chromium 库/起 provider（实测 250-630ms）；进程由无障碍服务
        // 保活，启动后 ~400ms 即热，此后任意时刻触发均命中热态。销毁即释放，稳态零内存
        // 增量、零后台功耗。
        mainHandler.postDelayed({ warmupWebViewChromium() }, WEBVIEW_WARMUP_DELAY_MS)
    }

    /** create→destroy 仅一次；失败静默（预热是优化，不是正确性依赖）。 */
    private fun warmupWebViewChromium() {
        if (webviewWarmed) return
        webviewWarmed = true
        val start = SystemClock.uptimeMillis()
        try {
            val webview = WebView(this)
            val created = SystemClock.uptimeMillis()
            webview.destroy()
            Log.i(
                TAG,
                "webview_chromium_warmup createMs=${created - start} destroyMs=${SystemClock.uptimeMillis() - created}",
            )
        } catch (t: Throwable) {
            Log.w(TAG, "webview_chromium_warmup_failed", t)
        }
    }
}
