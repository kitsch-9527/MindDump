# FlashCapsulePrototypeOverlayActivity finish原因日志交付文档

## 背景与问题

`FlashCapsulePrototypeOverlayActivity` 作为桌面快捷方式直达的悬浮胶囊入口，历史上出现过“Activity 被关闭但无法快速定位是谁触发 finish、在哪个生命周期阶段触发、是否发生重复 finish”的排查成本问题。  
本次改造目标是把 **finish 原因可观测性** 做完整：统一 finish 入口、补齐关键生命周期日志、明确入口 Intent 合法性与来源、并避免重复 finish 导致的日志噪音与行为不确定性。

## 本次改动范围（文件路径）

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashCapsulePrototypeOverlayActivity.kt`

## 详细改动点

### 1) finishWithReason：统一 finish 出口并携带原因

在 `FlashCapsulePrototypeOverlayActivity` 内新增/收敛 `finishWithReason(reason: String)`，将所有“结束当前悬浮 Activity”的路径统一到一个方法，日志包含：

- `reason`（业务原因，如 `onNavigateBack`、`open_capsule_in_app`）
- 生命周期状态（`lifecycle.currentState`）
- 运行态标志（`isFinishing`、`isChangingConfigurations`、`isDestroyed`）
- 任务与窗口信息（`taskId`、`isTaskRoot`、`windowFocus`）
- 完整 Intent 调试信息（source/action/data/categories/flags/extras/uriMatch/referrer 等）

### 2) 覆盖点：所有关键 finish 触发路径统一接入

当前已覆盖的 finish 触发点：

- 入口校验失败：  
  - `onCreate` 中 `validateOverlayEntry` 失败 -> `finishWithReason("onCreate_validate_failed")`
  - `onNewIntent` 中校验失败 -> `finishWithReason("onNewIntent_validate_failed")`
- UI 导航关闭：  
  - Compose 回退导航 `onNavigateBack` -> `finishWithReason("onNavigateBack")`
- 跳转主应用详情后关闭悬浮窗：  
  - `onCapsuleOpenInApp` -> `finishWithReason("open_capsule_in_app")`
  - 工具条进入主应用 `onToolbarOpenMainApp` -> `finishWithReason("toolbar_open_main_app")`

说明：当前回退处理采用 **Compose `BackHandler` 路径**（`FlashCapsulePrototypeDemoScreen` 内 `BackHandler(onBack = onNavigateBack)`），**未新增 Activity 级 `onBackPressed` callback**。

### 3) onUserLeaveHint：补齐离开前台场景观察点

在 Activity 增加 `onUserLeaveHint()` 日志埋点，便于识别“用户主动离开当前 Activity（如按 Home、最近任务切换等）”导致的状态切换，与业务主动 finish 区分。

### 4) 重复finish保护：finishRequested + duplicateFinishSkipLogged 防抖

为避免多路径近同时触发 finish：

- `finishRequested`：第一次进入 `finishWithReason` 即置位，后续重复触发直接短路。
- `duplicateFinishSkipLogged`：重复触发仅打印一次 `Skip duplicate finish`，既保留证据又避免日志洪泛。

效果：

- 保证 finish 调用幂等；
- 将“重复 finish”从隐性行为显式化为可检索日志；
- 降低排障时的噪声和误判风险。

## 关键日志样例（预期格式）

以下为预期日志片段格式（`TAG=FlashCapsuleOverlay`）：

```text
I/FlashCapsuleOverlay: Lifecycle stage=onCreate.beforeValidate lifecycle=INITIALIZED isFinishing=false isChangingConfigurations=false isDestroyed=false source=shortcut action=android.intent.action.VIEW data=minddump://flash-capsule-prototype-overlay ... uriMatch={scheme=true host=true path=true all=true} taskId=123 isTaskRoot=true referrer=null callingActivity=null

I/FlashCapsuleOverlay: Accept overlay entry stage=onCreate source=shortcut action=android.intent.action.VIEW data=minddump://flash-capsule-prototype-overlay ...

I/FlashCapsuleOverlay: Finish overlay reason=onNavigateBack lifecycle=RESUMED isFinishing=false isChangingConfigurations=false isDestroyed=false taskId=123 isTaskRoot=true windowFocus=true source=shortcut action=android.intent.action.VIEW ...

W/FlashCapsuleOverlay: Skip duplicate finish reason=onNavigateBack lifecycle=STARTED isFinishing=true isDestroyed=false taskId=123 isTaskRoot=true windowFocus=false source=shortcut action=android.intent.action.VIEW ...

I/FlashCapsuleOverlay: Lifecycle stage=onUserLeaveHint lifecycle=RESUMED isFinishing=false isChangingConfigurations=false isDestroyed=false source=shortcut action=android.intent.action.VIEW ...
```

## 验证步骤（adb logcat命令 + 触发路径）

### A. 启动日志过滤

```bash
adb logcat -v time | rg "FlashCapsuleOverlay|Finish overlay|Skip duplicate finish|onUserLeaveHint|Accept overlay entry|Reject overlay entry"
```

### B. 触发路径与预期

1. **桌面快捷方式进入悬浮胶囊**  
   - 操作：点击应用快捷方式“闪念胶囊”入口。  
   - 预期：出现 `onCreate.beforeValidate` + `Accept overlay entry stage=onCreate`。

2. **系统返回键关闭（Compose BackHandler 路径）**  
   - 操作：进入后按返回键。  
   - 预期：出现 `Finish overlay reason=onNavigateBack`；不应依赖 Activity 级 onBackPressed callback。

3. **长按胶囊项进入主应用详情后关闭悬浮窗**  
   - 操作：在胶囊列表长按某卡片。  
   - 预期：出现 `Finish overlay reason=open_capsule_in_app`。

4. **工具条设置按钮进入主应用后关闭悬浮窗**  
   - 操作：点击工具条齿轮按钮。  
   - 预期：出现 `Finish overlay reason=toolbar_open_main_app`。

5. **重复触发 finish 防抖验证**  
   - 操作：快速连续触发返回/收起等可能重复关闭动作。  
   - 预期：最多出现一次 `Skip duplicate finish ...`，且无异常崩溃。

6. **离开前台日志验证**  
   - 操作：悬浮窗可见时按 Home 或切到最近任务。  
   - 预期：出现 `Lifecycle stage=onUserLeaveHint`。

## 验收标准

- 所有关闭路径都通过 `finishWithReason`，可在日志中明确定位 `reason`。
- 日志中包含完整上下文（生命周期 + task/window + intent detail）。
- 回退路径确认来自 Compose `BackHandler`，无新增 Activity 级 onBackPressed callback 依赖。
- 重复 finish 受到 `finishRequested + duplicateFinishSkipLogged` 保护，重复日志仅一次。
- 非法入口（action/uri 不匹配）可观测为 `Reject overlay entry` 并带 rejection reason。

## 风险与回滚方案

### 风险

- 日志信息较丰富，调试构建下 logcat 输出量增加。
- 若外部调用方传入异常 intent，入口会被拒绝并直接 finish（这是预期防护行为，但可能暴露调用方问题）。

### 回滚方案

1. 如需快速回退可观测性增强，仅回退 `FlashCapsulePrototypeOverlayActivity.kt` 中的 finish/log 相关改动。
2. 若需整体回退“快捷方式直达 + 入口校验”，同时回退：
   - `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashCapsulePrototypeOverlayActivity.kt`
3. 回滚后保留最小启动链路验证：快捷方式可用、Activity 可进入、返回路径无崩溃。

## 后续建议

- 增加 `DeepLinkDispatchActivity` 作为统一深链网关，先做来源与参数归一化，再分发到业务 Activity。
- 清洗并固化 intent `flags` 策略（启动来源分层、避免历史 flags 叠加）。
- 将 `reason` 收敛为常量枚举（或 sealed class）并建立 reason 字典，降低拼写差异。
- 在埋点系统中接入 finish reason 统计，形成“关闭原因分布 + 异常来源”看板。
