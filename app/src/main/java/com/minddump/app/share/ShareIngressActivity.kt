package com.minddump.app.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.minddump.app.R
import com.minddump.app.share.domain.SaveSharedPayloadUseCase
import com.minddump.core.data.CapsuleRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 分享录入（17 号 M16 / 06 号 §7）：接收 [Intent.ACTION_SEND] /
 * [Intent.ACTION_SEND_MULTIPLE]，**入库即关**（R-01 单一数据源：写 CapsuleRepository，
 * 变更经 dataChanged 事件广播给 SPA/悬浮层增量刷新）。
 *
 * 迁移说明：6 月版仅把 extras 转发给 MainActivity 而无消费方（分享被静默丢弃）；
 * 本版按主仓 06 号 §7 设计直接入库，Toast 反馈后 finish。
 */
@AndroidEntryPoint
class ShareIngressActivity : ComponentActivity() {

    @Inject lateinit var capsuleRepository: CapsuleRepository
    @Inject lateinit var webBridge: com.minddump.app.web.MindDumpWebBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        persist(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        persist(intent)
    }

    private fun persist(intent: Intent?) {
        val incoming = intent ?: run {
            finish()
            return
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                SaveSharedPayloadUseCase(capsuleRepository).execute(this@ShareIngressActivity, incoming)
            }
            // 广播 dataChanged：SPA 与悬浮层增量刷新（R-01）
            result.getOrNull()?.let { capsuleId ->
                val saved = withContext(Dispatchers.IO) { capsuleRepository.getById(capsuleId) }
                webBridge.notifyCapsuleChanged("save", saved)
            }
            val messageRes = when {
                result.isSuccess -> R.string.share_ingress_saved
                result.exceptionOrNull()?.message == "share_empty_payload" ->
                    R.string.share_ingress_failed_empty
                else -> R.string.share_ingress_failed_save
            }
            Toast.makeText(this@ShareIngressActivity, getString(messageRes), Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
