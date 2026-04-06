# MindDump 一阶段代码实现计划与 UI 样式说明

状态：`可执行草案`

更新时间：`2026-04-06`

适用范围：`阶段 1（辅助功能优先主链路）`，对应 `AC-001/AC-003`，并兼容 `AC-004/AC-005` 的降级入口验证。

---

## 1. 阶段目标与范围

### 1.1 阶段目标

在当前模板工程基础上完成“可演示、可回归”的最小闭环（辅助功能方案）：

1. 长按音量下键被稳定识别（只触发一次，不误触发）。
2. 音量键入口走统一路由，拉起同一输入容器。
3. 监听开关可联动辅助功能开启状态检测与引导。
4. 无法监听时可通过降级入口（Tile/通知动作）进入输入容器。

### 1.2 In-Scope（本阶段必须完成）

- `A-01`：长按状态机骨架 + 基础防抖。
- `A-02`：`TriggerRouter` 主链路打通。
- `B-01A`：辅助功能服务声明、可用性检测与开启引导。
- `C-01A`：`VolumeKeyAccessibilityService` 长按识别可控。
- `C-03A`：降级通知/Tile 入口可用。

### 1.3 Out-of-Scope（本阶段不做）

- 媒体冲突深度策略（`D-01+`）仅保留策略接口，不做复杂场景覆盖。
- ROM 自动降级（`D-03`）本阶段只做“检测到不可用后展示替代入口”，不做完整自动探测矩阵。
- 录音与 ASR（`B-02`、`v1.1`）不进入本阶段交付。

---

## 2. 代码实现计划（按执行顺序）

### 2.1 任务拆解与文件落位

> 包路径统一在 `com.example.minddump` 下，遵守 `domain -> data/service -> ui` 顺序。

1) 领域接口与模型（先定义协议）

- `trigger/domain/TriggerManager.kt`
- `trigger/domain/TriggerRouter.kt`
- `core/model/TriggerEvent.kt`
- `core/model/CaptureIntent.kt`
- `core/model/CaptureResult.kt`
- `core/common/error/ErrorCode.kt`

2) 数据/服务实现（再接主链路）

- `trigger/data/VolumeKeyTriggerManager.kt`
- `trigger/data/TriggerRouterImpl.kt`
- `trigger/service/VolumeKeyAccessibilityService.kt`
- `trigger/service/AccessibilityEventBridge.kt`
- `settings/TriggerSettingsStore.kt`（开关 + 长按阈值）
- `settings/AccessibilityStatusChecker.kt`

3) UI 与设置入口（最后接可视化）

- `feature/flashnote/ui/FlashNoteScreen.kt`（最小文本输入容器）
- `settings/ui/TriggerSettingsScreen.kt`（开关 + 阈值）
- `app/navigation/AppNavHost.kt`（设置页与输入页最小导航）

4) DI 装配

- `di/AppModule.kt`
- `di/RepositoryModule.kt`

5) 测试最小集

- `app/src/test/.../VolumeKeyTriggerManagerTest.kt`（AC-001）
- `app/src/androidTest/.../VolumeKeyAccessibilityServiceTest.kt`（辅助功能主链路）

### 2.2 分步实施（建议 5 个工作日）

**D1：建立主干接口与状态机骨架**

- 先定义 `TriggerManager`、`TriggerRouter` 接口。
- 实现 `VolumeKeyTriggerManager` 四态：`Idle -> Pressing -> Triggered -> Cancelled`。
- 加入防重复触发保护（同一次按压仅触发一次事件）。

**D2：打通统一路由与输入容器**

- `TriggerRouterImpl` 接收 `source=volume_key`，统一分发到文本输入容器。
- 输入容器使用 Compose 最小页面（文本框 + 保存/取消）。
- 补充 traceId，保证后续埋点扩展不破协议。

**D3：接入设置、状态检测与配置持久化**

- 通过 DataStore 提供 `isVolumeTriggerEnabled`、`longPressThresholdMs`。
- 设置页可切换开关；阈值先固定默认值 650ms（滑杆 UI 可先展示但可读写）。
- 开关开启时检测辅助功能是否已授权，未授权则引导跳转系统辅助功能页。

**D4：完成辅助功能服务接线与降级入口**

- 辅助功能服务在授权开启后接收按键事件并产出 `TriggerEvent`。
- 无法监听时展示降级入口（Tile 或通知动作），仍可进入统一输入容器。
- 通知动作保留为“备份入口”，不作为主监听链路依赖。

**D5：联调、冒烟、收口**

- 针对 `AC-001/003` + 降级入口可达性执行手测与自动化最小回归。
- 输出阶段报告：通过率、阻断项、残留风险。

### 2.3 验收映射（本阶段）

| 交付项 | 对应用例 | 通过标准 |
|---|---|---|
| 长按识别稳定 | AC-001 | 长按触发单次、短按不触发、无崩溃 |
| 统一入口路由 | AC-003 | `volume_key` 进入统一输入容器 |
| 辅助功能开启引导 | （新增）阶段内验收 | 开关开启后未授权可一跳到系统设置，返回后状态刷新 |
| 降级入口可达 | AC-005（降级语义） | 主链路不可用时，Tile/通知动作可进入输入容器 |

---

## 3. 相关 UI 样式说明（阶段 1）

### 3.1 设计基线

- 框架：Jetpack Compose + Material 3。
- 主题：沿用 `MindDumpTheme`，支持动态取色（Android 12+）。
- 风格关键词：`轻打扰`、`高可读`、`低操作成本`。

### 3.2 视觉令牌（建议值）

**颜色语义**

- `Primary`：关键操作（保存、开启监听）。
- `Secondary`：次级入口（进入设置）。
- `Error`：不可恢复错误提示（本阶段尽量少出现）。
- `Surface`：卡片/浮层背景，保证前台应用上方可读。

**字体层级**

- 页面标题：`titleLarge`
- 模块标题：`titleMedium`
- 正文/说明：`bodyMedium`
- 辅助说明：`bodySmall`

**间距与圆角**

- 主间距栅格：`4dp` 基线，常用 `8/12/16/24dp`
- 卡片圆角：`12dp`
- 输入容器圆角：`16dp`
- 触控最小命中：`48dp`

### 3.3 组件规范（按页面）

#### A. 触发设置页（`TriggerSettingsScreen`）

- 顶部：标题“快捷触发设置” + 简短说明文案。
- 关键控件：
  - `Switch`：监听音量下键（默认关闭）。
  - `Slider`：长按阈值 500-800ms（默认 650ms）。
  - `StatusRow`：辅助功能状态（已开启/未开启）。
  - `PrimaryButton`：`去开启辅助功能`（仅未授权时展示）。
- 交互规则：
  - 开关关闭时，阈值控件置灰不可操作。
  - 开关切换后给轻反馈（Snackbar 或 Toast）。
  - 开关开启且辅助功能未授权时，不报错中断，显示引导卡片。

#### B. 文本输入容器（`FlashNoteScreen`）

- 布局：底部弹出式输入容器（优先 BottomSheet 风格）。
- 最小元素：
  - 顶部标题“快速记录”
  - 多行输入框（自动聚焦）
  - 底部双按钮：`取消` / `保存`
- 状态反馈：
  - 保存成功：轻微震动或 Toast“已保存”
  - 保存失败：显示错误文案，不清空已输入内容

#### C. 降级入口通知（备用）

- 通知标题：`闪念快捷记录入口`
- 通知正文：`当前设备未稳定支持按键监听，可用备用入口`
- Action：
  - `立即记录`（高频动作，放第一位）
  - `进入设置`（低频动作，放第二位）
- 样式要求：
  - 文案明确，不使用技术术语。
  - 不展示敏感信息，不含输入内容预览。

### 3.4 动效与反馈

- 页面切换：默认 Material 动画，时长建议 `200-300ms`。
- 开关切换：系统默认动画即可，不叠加复杂转场。
- 成功反馈：优先轻反馈（Snackbar/Toast/Haptic），避免侵入式弹窗。

### 3.5 深色模式与可访问性

- 所有文字与背景对比度 >= WCAG AA（普通文本至少 4.5:1）。
- 支持系统字体缩放到 1.3x 时不截断关键按钮文本。
- 输入框、按钮、Switch 均满足 TalkBack 可读标签。

---

## 4. 风险与应对（阶段 1 视角）

| 风险 | 影响 | 应对 |
|---|---|---|
| 长按状态机误触发 | 用户误操作、体验不稳定 | 增加按压时长判定与重复触发锁 |
| 辅助功能未授权 | 主链路不可用 | 设置页状态检测 + 一键跳转授权页 + 返回后自动刷新 |
| ROM 不回调按键事件 | 某些机型无法触发 | 保底提供 Tile/通知动作入口，确保可达输入容器 |
| UI 与主题不一致 | 视觉割裂 | 全部基于 Material 3 token，不写硬编码颜色 |

---

## 5. 阶段完成定义（DoD）

- `AC-001/003` 通过，且降级入口可达，无 P0 阻断问题。
- 主链路代码按既定目录落位，接口先于实现。
- 至少具备 1 个状态机单测与 1 个辅助功能相关集成测试。
- 设置页（含辅助功能引导）、降级通知、输入容器三类 UI 均可演示且文案可用。
- 输出《阶段 1 冒烟报告》并记录残留风险进入下一阶段。

