package com.minddump.core.external

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 智能侧边栏外部动作白名单（21 号 §2/§5.2）。
 *
 * Intent 组装方式逆向自 ColorOS `com.coloros.smartsidebar` 的四个 Tool 类
 * （WechatScanTool / WechatPayCodeTool / AlipayScanTool / AlipayPayCodeTool），
 * 即微信/支付宝自声明的快捷方式入口，与系统长按图标同源。
 *
 * 安全约束：面板只传 actionId，不传 URI/Intent——白名单是唯一组装来源。
 * OPPO 原实现的 `chInfo=ch_oppoSide` 渠道位、助手屏依赖、多窗口特判均不复刻。
 */
enum class ExternalActions(
    val id: String,
    val dependentPkg: String,
    val buildIntent: () -> Intent,
) {
    WECHAT_SCAN(
        "wechat_scan",
        "com.tencent.mm",
        {
            Intent("com.tencent.mm.action.BIZSHORTCUT")
                .setPackage("com.tencent.mm")
                .putExtra("LauncherUI.From.Scaner.Shortcut", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        },
    ),
    WECHAT_PAYCODE(
        "wechat_paycode",
        "com.tencent.mm",
        {
            Intent("com.tencent.mm.ui.ShortCutDispatchAction")
                .setPackage("com.tencent.mm")
                .setComponent(
                    ComponentName("com.tencent.mm", "com.tencent.mm.ui.ShortCutDispatchActivity"),
                )
                .putExtra("LauncherUI.Shortcut.LaunchType", "launch_type_offline_wallet")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    ),
    ALIPAY_SCAN(
        "alipay_scan",
        "com.eg.android.AlipayGphone",
        {
            Intent(Intent.ACTION_VIEW, Uri.parse("alipays://platformapi/startapp?appId=10000007"))
                .setPackage("com.eg.android.AlipayGphone")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        },
    ),
    ALIPAY_PAYCODE(
        "alipay_paycode",
        "com.eg.android.AlipayGphone",
        {
            Intent(Intent.ACTION_VIEW, Uri.parse("alipays://platformapi/startapp?appId=20000056"))
                .setPackage("com.eg.android.AlipayGphone")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        },
    ),
    ;

    /** 包可见性依赖 manifest `<queries>` 的两条 package 声明（21 号 §5.2）。 */
    fun isAvailable(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(dependentPkg, 0)
    }.isSuccess

    companion object {
        fun byId(id: String): ExternalActions? = entries.firstOrNull { it.id == id }
    }
}
