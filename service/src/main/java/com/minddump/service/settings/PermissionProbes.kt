package com.minddump.service.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.minddump.service.ReminderNotificationHelper
import com.minddump.service.a11y.recovery.model.AccessibilityHealthSnapshot

/**
 * 权限状态读取所需的系统探针。把 Android API 调用抽到接口，[PermissionStatusReader]
 * 可在纯 JVM 测试中覆盖 API 26/31/33/34 分支。
 */
interface PermissionProbes {
    val apiLevel: Int

    fun hasPermission(permission: String): Boolean

    fun accessibilitySnapshot(): AccessibilityHealthSnapshot

    fun areNotificationsEnabled(): Boolean

    /** null = 渠道尚未创建/无法判断，不应当作“已阻断”。 */
    fun notificationChannelBlocked(): Boolean?

    fun canScheduleExactAlarms(): Boolean

    fun canUseFullScreenIntent(): Boolean

    fun canDrawOverlays(): Boolean

    fun autostart(): AutostartCheckResult
}

/**
 * 运行时权限“是否请求过/是否永久拒绝”的本地记录。
 *
 * Android 没有永久拒绝的直接 API；`shouldShowRequestPermissionRationale=false`
 * 同时可能表示“从未请求”。因此必须在请求前后记录状态（06 号计划 §4.3）。
 */
interface RuntimePermissionHistory {
    fun hasRequested(id: PermissionId): Boolean

    fun isPermanentlyDenied(id: PermissionId): Boolean

    fun markRequested(id: PermissionId)

    /**
     * @param wasRequestedBefore 本次请求之前是否已请求过；用于区分“首次拒绝”与“永久拒绝”。
     */
    fun recordResult(
        id: PermissionId,
        granted: Boolean,
        showRationale: Boolean,
        wasRequestedBefore: Boolean,
    )

    fun clearPermanent(id: PermissionId)
}

object NoopRuntimePermissionHistory : RuntimePermissionHistory {
    override fun hasRequested(id: PermissionId): Boolean = false
    override fun isPermanentlyDenied(id: PermissionId): Boolean = false
    override fun markRequested(id: PermissionId) = Unit
    override fun recordResult(
        id: PermissionId,
        granted: Boolean,
        showRationale: Boolean,
        wasRequestedBefore: Boolean,
    ) = Unit

    override fun clearPermanent(id: PermissionId) = Unit
}

/** SharedPreferences 实现；只存布尔标记，不涉及权限数据本身。 */
class SharedPreferencesRuntimePermissionHistory(context: Context) : RuntimePermissionHistory {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override fun hasRequested(id: PermissionId): Boolean =
        prefs.getBoolean(keyRequested(id), false)

    override fun isPermanentlyDenied(id: PermissionId): Boolean =
        prefs.getBoolean(keyPermanent(id), false)

    override fun markRequested(id: PermissionId) {
        prefs.edit().putBoolean(keyRequested(id), true).apply()
    }

    override fun recordResult(
        id: PermissionId,
        granted: Boolean,
        showRationale: Boolean,
        wasRequestedBefore: Boolean,
    ) {
        val permanent = !granted && !showRationale && wasRequestedBefore
        prefs.edit()
            .putBoolean(keyRequested(id), true)
            .putBoolean(keyPermanent(id), permanent)
            .apply()
    }

    override fun clearPermanent(id: PermissionId) {
        prefs.edit().putBoolean(keyPermanent(id), false).apply()
    }

    private fun keyRequested(id: PermissionId) = "requested_${id.wireName}"

    private fun keyPermanent(id: PermissionId) = "permanent_${id.wireName}"

    private companion object {
        const val PREFS_NAME = "permission_request_history"
    }
}

/** Android 系统 API 的真实探针；线程安全（均为无状态查询）。 */
class AndroidPermissionProbes(
    private val context: Context,
    private val accessibilityChecker: AccessibilityStatusChecker,
) : PermissionProbes {

    override val apiLevel: Int = Build.VERSION.SDK_INT

    override fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    override fun accessibilitySnapshot(): AccessibilityHealthSnapshot =
        accessibilityChecker.snapshot()

    override fun areNotificationsEnabled(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    override fun notificationChannelBlocked(): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        // 渠道未创建时 getNotificationChannel 返回 null：按未知处理，不误判为阻断。
        val channel = manager.getNotificationChannel(ReminderNotificationHelper.CHANNEL_ID_DEFAULT)
            ?: return null
        return channel.importance == NotificationManager.IMPORTANCE_NONE
    }

    override fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    override fun canUseFullScreenIntent(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.canUseFullScreenIntent()
    }

    override fun canDrawOverlays(): Boolean = OverlayPermissionHelper.canDrawOverlays(context)

    override fun autostart(): AutostartCheckResult = AutostartPermissionHelper.check(context)

    /** 供桥的运行时申请白名单使用；不接受任意权限字符串。 */
    companion object {
        fun runtimePermissionFor(id: PermissionId): String? = when (id) {
            PermissionId.MICROPHONE -> Manifest.permission.RECORD_AUDIO
            PermissionId.CAMERA -> Manifest.permission.CAMERA
            PermissionId.NOTIFICATIONS -> Manifest.permission.POST_NOTIFICATIONS
            else -> null
        }
    }
}
