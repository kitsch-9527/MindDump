package com.minddump.app.permission

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.minddump.service.settings.AndroidPermissionProbes
import com.minddump.service.settings.PermissionId
import com.minddump.service.settings.RuntimePermissionHistory
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PermissionRequestResult(
    val granted: Boolean,
    val permanentlyDenied: Boolean,
)

class PermissionRequestInProgressException : IllegalStateException("permission_request_in_progress")

class PermissionNotRequestableException : IllegalArgumentException("permission_not_requestable")

class NoActivityHostException : IllegalStateException("no_activity_host")

class PermissionRequestLaunchException(cause: Throwable) :
    IllegalStateException("permission_request_failed", cause)

/**
 * 将 ActivityResult 的运行时权限申请包装为 suspend 调用（06 号计划 A4）。
 *
 * 由 `MindDumpWebView` 绑定 `ActivityResultLauncher`；Bridge 只持有 host 并调用
 * [request]。同一时刻只允许一个 pending；Activity 销毁时 [dispose] 取消等待。
 */
class PermissionRequestHost(
    private val activity: ComponentActivity,
    private val history: RuntimePermissionHistory,
) {

    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var launcher: ((String) -> Unit)? = null

    @Volatile
    private var pending: CompletableDeferred<Boolean>? = null

    @Volatile
    private var pendingId: PermissionId? = null

    fun bind(launch: (String) -> Unit) {
        launcher = launch
    }

    fun onResult(granted: Boolean) {
        pending?.complete(granted)
    }

    fun dispose() {
        launcher = null
        pending?.cancel()
        pending = null
        pendingId = null
        inFlight.set(false)
    }

    suspend fun request(id: PermissionId): PermissionRequestResult {
        val permission = AndroidPermissionProbes.runtimePermissionFor(id)
            ?: throw PermissionNotRequestableException()
        if (id == PermissionId.NOTIFICATIONS &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            // 33 以下没有 POST_NOTIFICATIONS 运行时权限；通知开关走 openPermissionSettings。
            throw PermissionNotRequestableException()
        }
        if (ContextCompat.checkSelfPermission(activity, permission) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            history.clearPermanent(id)
            return PermissionRequestResult(granted = true, permanentlyDenied = false)
        }
        if (!inFlight.compareAndSet(false, true)) {
            throw PermissionRequestInProgressException()
        }
        val deferred = CompletableDeferred<Boolean>()
        pending = deferred
        pendingId = id
        val wasRequestedBefore = history.hasRequested(id)
        try {
            val launch = launcher ?: throw NoActivityHostException()
            withContext(Dispatchers.Main) {
                try {
                    launch(permission)
                } catch (t: Throwable) {
                    throw PermissionRequestLaunchException(t)
                }
            }
            history.markRequested(id)
            val granted = deferred.await()
            val showRationale = withContext(Dispatchers.Main) {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            }
            history.recordResult(
                id = id,
                granted = granted,
                showRationale = showRationale,
                wasRequestedBefore = wasRequestedBefore,
            )
            return PermissionRequestResult(
                granted = granted,
                permanentlyDenied = !granted && !showRationale && wasRequestedBefore,
            )
        } finally {
            pending = null
            pendingId = null
            inFlight.set(false)
        }
    }
}
