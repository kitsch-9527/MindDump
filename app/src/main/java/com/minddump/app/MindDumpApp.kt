package com.minddump.app

import android.app.Application
import android.util.Log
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
    }

    @Inject
    lateinit var capsuleRepository: CapsuleRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
    }
}
