# gkd-kit/gkd 无障碍相关「保活」实现说明

本文基于 [gkd-kit/gkd](https://github.com/gkd-kit/gkd) 仓库源码的阅读整理，说明该项目在**无障碍服务可用性、进程被系统回收后的恢复、以及用户可感知的常驻提示**方面采用的技术组合。  
「保活」在工程语境里通常指：**降低被系统杀进程的概率**，以及在服务异常或应用被结束后**提供可操作的恢复路径**；并非绕过 Android 后台限制。

---

## 1. 总体思路

GKD 不把「保活」全部押在 `AccessibilityService` 本身，而是组合使用：

| 手段 | 作用 |
|------|------|
| **无障碍叠加层 1×1 透明 View** | 在无障碍已连接时挂一个系统层窗口，提高服务侧「有界面附着」时的存活与调度表现（因设备而异）。 |
| **前台服务 `StatusService` + 通知** | 应用进程以合法前台形态常驻，展示运行状态；依赖通知权限与 Android 14+ 的「特殊用途前台服务」相关授权。 |
| **快捷设置磁贴（QS Tile）** | 用户把磁贴固定在面板后，下拉即可触发逻辑，在文档/UI 中称为「无感保活」的**用户操作入口**（非系统级无感保活）。 |
| **`WRITE_SECURE_SETTINGS` 写 `ENABLED_ACCESSIBILITY_SERVICES`** | 在已授权前提下，通过修改安全设置列表**程序化开启或重启**无障碍服务。 |
| **服务类名采用系统常见命名** | Manifest 中无障碍实现类为 `com.google.android.accessibility.selecttospeak.SelectToSpeakService`，实际继承自项目内 `A11yService`，与社区讨论中「部分 ROM 对无障碍组件名的策略」有关（见下文引用）。 |

以上代码分散在 `A11yService.kt`、`StatusService.kt`、`GkdTileService.kt`、`SelectToSpeakService.kt`、`AndroidManifest.xml` 等文件中。

---

## 2. 无障碍服务实现与生命周期

- **实际逻辑类**：`li.songe.gkd.service.A11yService`，继承 `AccessibilityService`，在 `onServiceConnected` 时走 `onA11yConnected()` 回调链。
- **Manifest 注册的组件**：`com.google.android.accessibility.selecttospeak.SelectToSpeakService`，仅一行继承 `A11yService()`，见仓库内注释指向的讨论：  
  [Assists #12 评论](https://github.com/ven-coder/Assists/issues/12#issuecomment-2684469065)。
- **无障碍描述**：`res/xml/ab_desc.xml` 中声明事件类型、检索窗口内容、手势、截图等能力；`android:settingsActivity` 指向 `MainActivity`，便于从系统设置跳回应用。

`A11yService` 内通过 `useAliveFlow(A11yService.isRunning)` 在 `onCreate` / `onDestroy` 时维护 `MutableStateFlow`，供全局判断无障碍是否在运行。

---

## 3. 无障碍叠加层（代码中明确称为「无障碍保活」）

在 `A11yService.kt` 末尾的扩展函数 `useAliveOverlayView()` 中实现：

- 在 **`onA11yConnected`** 时向 `WindowManager` 添加一个 **1×1 像素**、`TYPE_ACCESSIBILITY_OVERLAY` 的透明 `View`。
- `flags` 含 `FLAG_NOT_TOUCHABLE`、`FLAG_NOT_FOCUSABLE`，不拦截触摸与焦点。
- **`onDestroyed`** 时移除该 View。
- `addView` 失败时捕获异常并 Toast：**「添加无障碍保活失败」**，提示用户重启无障碍。

设计意图（推断）：利用无障碍服务允许的**叠加层窗口**，使系统将该服务与「有叠加窗口的辅助功能」上下文关联；具体效果依赖 OEM 与 Android 版本。

---

## 4. 前台服务与常驻通知（`StatusService`）

- `A11yService` 在 `onCreated` 中调用 **`StatusService.autoStart()`**。
- `StatusService` 在 `onCreated` 里使用 **`abNotif.notifyService()`** 调用 `ServiceCompat.startForeground(...)`，通知文案默认包含 **「无障碍正在运行」**（定义于 `notif/Notif.kt` 的 `abNotif`）。
- `StatusService.autoStart()` 仅在配置允许且 **`needRestart`** 为真时启动：需开启状态服务、通知权限、`foregroundServiceSpecialUseState`（特殊用途前台服务 AppOp）等条件满足。
- Manifest 中为 `StatusService` 声明 **`foregroundServiceType="specialUse"`**，并配置 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 说明用途，以符合 Android 14+ 对特殊用途 FGS 的要求。

因此：**进程侧「保活」的主力之一是合法的前台服务 + 持续通知**，而非无障碍服务单独对抗杀进程。

---

## 5. 程序化重启无障碍（`WRITE_SECURE_SETTINGS`）

`GkdTileService.kt` 中与保活/恢复强相关：

- **`switchA11yService()`**：通过 `Settings.Secure.ACCESSIBILITY_ENABLED` 与 **`ENABLED_ACCESSIBILITY_SERVICES`** 列表，先移除再添加本应用的无障碍 `ComponentName`（`A11yService.a11yCn`），并 `delay` 等待系统重启服务；用于磁贴开关或异常恢复。
- **`fixA11yService()`**：若检测到列表中仍包含本服务但 `A11yService.isRunning` 为 false，则视为**无障碍故障**，同样执行移除→等待→再加回列表的「重启」流程。
- **`fixRestartAutomatorService()`**：在 `enableAutomator` 为真时，根据当前模式调用 `fixA11yService()` 或 Shizuku 自动化连接。

应用在 `AndroidManifest` 中声明了 **`WRITE_SECURE_SETTINGS`**（签名/ADB 等渠道授权，普通商店应用通常无法随意获得）。该能力用于**自动重新打开无障碍**，与「被杀后用户点一下磁贴即可恢复」形成配合。

---

## 6. UI 中的「无感保活」

`AuthA11yPage.kt` 中「无感保活」按钮弹窗说明的要点是：

1. 在通知栏快捷开关区域添加 **名为应用名的磁贴**；
2. 磁贴在面板中**可见**时，系统杀后台或应用崩溃后，用户**下拉通知/快捷开关**即可触发恢复逻辑（与 `fixRestartAutomatorService`、磁贴点击等联动）。

这是**降低用户操作成本**的设计说明，并非隐藏后台运行的系统级「无感」机制。

---

## 7. 其他辅助手段

- **`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`**：Manifest 已声明；设置页中可引导用户忽略电池优化（主要改善后台限制与 Doze 下的行为，与无障碍保活为互补关系）。
- **Shizuku 路径**：自动化模式走 `UiAutomation`，与纯无障碍模式的保活路径不同，本文不展开。

---

## 8. 小结与边界

GKD 的「无障碍保活」在代码层面主要指：

1. **1×1 `TYPE_ACCESSIBILITY_OVERLAY` 叠加层**（`A11yService.useAliveOverlayView`）；  
2. **`StatusService` 前台常驻通知**拉起的进程优先级与用户可见状态；  
3. **安全设置写入 + 磁贴/Activity 入口**实现故障后重启无障碍。

无法保证在所有 ROM 上等同效果；Android 对无障碍、前台服务、电池与后台的限制持续收紧，实际行为需结合具体系统版本与厂商策略验证。

---

## 参考

- 项目主页：[gkd-kit/gkd](https://github.com/gkd-kit/gkd)  
- `SelectToSpeakService` 命名相关讨论：[ven-coder/Assists#12](https://github.com/ven-coder/Assists/issues/12#issuecomment-2684469065)

*说明：若上游仓库变更，请以 [gkd-kit/gkd](https://github.com/gkd-kit/gkd) 官方代码为准。*
