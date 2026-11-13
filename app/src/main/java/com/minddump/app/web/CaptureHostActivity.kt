package com.minddump.app.web

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.minddump.app.ui.fold.PostureBus

/**
 * 输入泡宿主（17 号 M02，迁移骨架）：translucent 无障碍窗级 Activity。
 *
 * - `showWhenLocked` + `turnScreenOn`（R-06：录音锁屏可用）；
 * - 喂入 PostureBus（16 号 §2：有 Activity 的组件负责喂，悬浮层只读）；
 * - 泡 UI（三态泡/MINI_PILL/混合输入，M02 全量）由 Phase 2 · 团队 A（A4）填充；
 * - `minddump://capture` 快捷方式转发由 B5 接线。
 */
class CaptureHostActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        // PostureBus 喂入（STARTED collect / STOPPED 移除，见 PostureBus.attach）
        lifecycle.addObserver(PostureBus.attach(this, source = postureSourceTag))
    }

    companion object {
        private const val postureSourceTag = "capture_host"
    }
}
