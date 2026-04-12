# 悬浮侧滑胶囊演示界面：全功能接入 AI 执行计划

> 版本：v1.0  
> 日期：2026-04-12  
> 状态：可执行（面向后续 AI 分批落地）  
> 目标平台：Android（Compose）

---

## 1. 目标与约束

### 1.1 本次目标

将现有 `FlashCapsulePrototypeDemoScreen` 从“静态视觉原型”升级为“可在真实数据上运行的悬浮侧滑信息面板”，满足：

1. 悬浮于其他 App 之上，背景透明（无全屏遮罩底）。
2. 进入交互使用“长按 App 图标 -> 快速入口”触发；进入后默认展开为右侧窄面板，并支持收起为贴边胶囊把手。
3. 展示“待办信息 + 提醒信息”的快速扫读视图。
4. 接入当前已有本地数据链路（`flash_capsules` + `capsule_reminders`）与已有触发流程。
5. 交互节奏、层级与“锤子闪念胶囊侧滑体验”一致（体验模式对齐，不复刻品牌资产）。

### 1.2 强约束

- 不新增云同步能力，不改动同步字段语义。
- 不替换现有语音引擎，不重写输入主流程。
- 不引入侵入式全屏背景；保持“悬浮轻打扰”。
- 不破坏当前 `FlashNoteOverlayActivity` 与 `CapsuleOverlayController` 的可用性。

---

## 2. 现状审计（与目标差距）

### 2.1 已有能力（可复用）

- **数据层**
  - `CapsuleRepository.observeActiveDesc()`：可观察未删除胶囊。
  - `ReminderRepository`：已有提醒创建/取消流程。
  - `ReminderDao`：已有按胶囊查询、按状态同步查询能力。
- **入口与流程**
  - 导航已存在原型页路由：`flash_capsule_prototype`。
  - 悬浮入口链路已具备：`FlashNoteOverlayActivity` 与 `CapsuleOverlayController`。
- **UI 资产**
  - 已有胶囊 Token 与通用组件（`CapsuleCard`、`CapsuleStripCard`、状态色等）。

### 2.2 关键差距

- `FlashCapsulePrototypeDemoScreen` 当前使用本地硬编码 `demoCapsules`，未接真实数据。
- 无“待办 + 提醒”统一聚合 ViewModel。
- 无“提醒即将到期排序”与“待办显示优先级”策略。
- 原型页仅在应用内演示，未打通到真实悬浮 Service Overlay 展示链路。

---

## 3. 目标交互定义（工程版）

### 3.1 形态

- **展开态（默认）**：右侧窄列（宽度约 156dp~176dp），显示工具栏 + 胶囊列表。
- **收起态（次级）**：收起后为右侧中上区域胶囊把手，可上下拖动微调位置并再次展开。
- **背景**：界面根层透明，不绘制全屏纯色背景。

### 3.2 列表信息结构

每条胶囊统一为：

- `色标/类型`（沿用 capsuleType 对应语义色）
- `主文案`（1 行省略）
- `辅助标识`（提醒时间/状态图标/待办标记）

### 3.3 数据定义（本期）

- **待办信息（Todo View）**：当前以“未删除胶囊”作为待办池（`flash_capsules.deletedAt IS NULL`）。
- **提醒信息（Reminder View）**：`status=active` 且时间未过期的提醒，按 `remindAtMillis` 升序。
- **聚合排序**：先显示“有 active reminder 的胶囊”，再显示普通待办胶囊。

> 说明：现阶段无独立“待办完成状态”字段。本期不做 schema 变更，使用“胶囊未删除 + 提醒状态”支撑快速查看目标。

---

## 4. 技术方案

### 4.1 新增/改造数据聚合层

新增 `FlashCapsuleOverlayFeedRepository`（或等价 UseCase）：

- 输入：
  - `CapsuleRepository.observeActiveDesc()`
  - `ReminderDao` 新增 Flow 查询（active + upcoming）
- 输出：
  - `Flow<List<OverlayCapsuleItem>>`（UI 可直接渲染的数据结构）

建议新增 DAO 查询：

- `observeActiveUpcoming(nowMillis: Long): Flow<List<ReminderEntity>>`
- 如需减少 N+1，增加 JOIN 查询返回 `capsule + reminder` 视图模型。

### 4.2 新增演示页状态模型

新增：

- `FlashCapsuleOverlayDemoViewModel`
- `FlashCapsuleOverlayDemoUiState`
- `OverlayCapsuleItem` / `OverlayPanelState(Expanded/Collapsed)`

状态最小集合：

- `items`
- `isLoading`
- `error`
- `panelState`
- `collapsedOffsetY`

### 4.3 UI 实现策略

在 `FlashCapsulePrototypeDemoScreen` 上执行“保留结构、替换数据”：

1. 保留“默认展开 -> 手动收起 -> 再次展开”的手势骨架与侧滑动画节奏。
2. 删除硬编码 `demoCapsules`，改为订阅 ViewModel `items`。
3. 根布局去除 `DemoBackdrop`，改为透明层（仅面板自身绘制）。
4. 行项操作统一：
   - 点击条目 -> 打开详情 `capsule_detail/{id}`
   - 快捷按钮（可选）-> 触发编辑或标记入口（仅走现有流程）

### 4.4 悬浮链路接入

分两步：

- **Step A（应用内可验）**：先保持导航路由演示页可运行，确保真实数据正确显示。
- **Step B（系统悬浮接入）**：在 `CapsuleOverlayController` 新增“Feed 模式内容”切换（输入面板/信息面板），由触发源或设置项决定展示模式。

---

## 5. 文件级任务清单

## B0：数据与状态打底（Owner：Data Agent）

- `feature/capsule/data/local/ReminderDao.kt`
- `feature/capsule/data/ReminderRepository.kt`
- `feature/flashnote/ui` 新增聚合模型/仓库文件

交付：

- 可观察的“待办+提醒”聚合 Flow
- 单测：排序、过滤、空数据

## B1：原型页真实化（Owner：UI Agent）

- `feature/flashnote/ui/FlashCapsulePrototypeDemoScreen.kt`
- 新增 `FlashCapsuleOverlayDemoViewModel.kt`（含 Factory）
- `app/navigation/AppNavHost.kt`（注入 VM 依赖）

交付：

- 去硬编码数据
- 保持“默认展开优先”的侧滑体验，并保留收起拖动能力
- 背景透明

## B2：流程接入（Owner：Flow Agent）

- `trigger/service/overlay/CapsuleOverlayController.kt`
- `settings/ui/TriggerSettingsScreen`（若需新增开关）
- 可能涉及 `TriggerRouter` 的模式标识传递

交付：

- 支持选择“输入面板 / 信息面板”
- 不影响现有快速记录链路

## B3：质量与回归（Owner：QA Agent）

- ViewModel 单测
- Compose UI 冒烟测试
- 真机手测脚本（桌面、第三方 App、锁屏后返回）

---

## 6. 验收标准（DoD）

全部满足才可放行：

1. 悬浮信息面板在其他 App 前台可展示，且无全屏背景遮挡。
2. 默认展开入场与后续收起/展开切换的动效节奏稳定，无明显卡顿。
3. 列表数据来自真实数据库，不含硬编码示例数据。
4. 提醒信息与待办信息可区分，并按规则排序。
5. 点击条目可进入现有详情流程，且提醒/删除后状态可刷新。
6. 不回归原有输入型 Overlay 保存流程。

---

## 6.5 执行看板与 KPI

> 口径：按自然日统计；**绿**达标、**黄**预警、**红**阻塞发版/并线。未接入遥测的项以「本地/手测记录」填数，并注明数据来源。

### 6.5.1 进度指标

| 指标 | 定义 | 绿 | 黄 | 红 |
|------|------|----|----|-----|
| **批次完成率** | 当日计划批次（B0–B3）中达到 DoD 并合入主线的比例 | ≥100% 按计划 | 有 1 个批次延期 ≤1 天 | 任一批次延期 >1 天或当周计划整体落后 |
| **阻塞率** | `阻塞项数 / 当日活跃批次任务数`（阻塞=缺权限/设计未定/依赖接口未合并/环境问题不可绕过） | 0% | ≤10% | >10% 或存在跨日未解除的 P0 阻塞 |
| **返工率** | `验收不通过需回退或重开的次数 / 当日交付次数`（含 CI 失败、DoD 未过、评审要求重做） | ≤10% | 10%–25% | >25% 或同一批次连续 2 次不通过 |

### 6.5.2 质量指标

| 指标 | 定义 | 绿 | 黄 | 红 |
|------|------|----|----|-----|
| **崩溃** | Debug/内测包：Monkey 或手测脚本覆盖路径下 **0 崩溃**；若已接 Firebase：**crash-free users ≥ 99.9%**（滚动 7 日） | 达标 | 偶发 1 次可复现路径待修 | 必现崩溃或 crash-free < 99.5% |
| **ANR** | 同场景下 **0 ANR**；已接 Play vitals：**ANR 率 ≤ 0.47%**（与 Google 不良体验阈值同量级，按你们实际渠道调整） | 0 / 低于阈值 | 单点可复现 ANR 未修 | 多机型 ANR 或超阈值 |
| **Lint** | `./gradlew :app:lintDebug`：**0 Error**；Warning 为技术债计数 | Error=0 且 W≤基线+5 | Error=0 且 W 超基线 6–15 | 存在 Error 或 W 陡增 >15 |
| **单测通过率** | `testDebugUnitTest`：**全部通过** | 100% | 有跳过用例但主路径全绿 | 任一失败或未修复的 flaky |
| **UI 回归缺陷数** | 当次范围相关的 **P0/P1 可视化/交互缺陷**（含真机手测清单） | 0 | P1≤1 且 0 P0 | 任 1 个 P0 或 P1>1 |

### 6.5.3 体验指标

| 指标 | 定义 | 绿 | 黄 | 红 |
|------|------|----|----|-----|
| **首帧展开时延** | 从触发展开到首帧稳定呈现（列表骨架或首屏内容）的 **P95 耗时**（Systrace/录屏打点/人工秒表） | P95 ≤120ms | 120–200ms | P95 >200ms 或主观「明显顿一下」 |
| **侧滑动画丢帧** | 单次展开/收起交互内 **掉帧帧数**（Profiler GPU/FrameTimeline；无工具时录屏 120fps 目测） | ≤2 帧 | 3–5 帧 | >5 帧或连续卡顿 |
| **误触率** | `误触次数 / 有效展开意图次数`（手测：10 分钟任务脚本，含边缘握持、游戏/视频全屏） | ≤5% | 5%–10% | >10% 或同一路径重复误触 |

### 6.5.4 每日状态播报模板

```text
【MindDump · 悬浮侧滑胶囊】YYYY-MM-DD

进度：批次完成率 __%（计划 __ / 完成 __）| 阻塞率 __%（__ 项）| 返工率 __%
质量：崩溃 __ | ANR __ | Lint E__ W__（基线 __）| 单测 __/__
体验：首帧 P95 __ms | 动画掉帧 __ | 误触 __%（样本 __）
当日结论：绿 / 黄 / 红 —— 一句话原因
明日焦点：最多 3 条
风险/依赖：无 / 列出 owner
```

---

## 7. 风险与应对

- **风险 1：查询性能抖动**
  - 应对：优先在 DAO 侧完成过滤与排序，UI 不做重计算。
- **风险 2：Overlay 双模式冲突**
  - 应对：加显式模式枚举与默认回退到“输入模式”。
- **风险 3：透明背景下可读性下降**
  - 应对：仅面板实体保留阴影和半透明底，提升对比度。
- **风险 4：提醒状态时序不一致**
  - 应对：统一以 DB 状态为准；Receiver 触发后刷新对应 Flow。

---

## 8. 执行命令（每批次）

- `./gradlew :app:assembleDebug`
- `./gradlew :app:lintDebug`
- `./gradlew :app:testDebugUnitTest`

涉及悬浮交互回归时补充：

- `./gradlew :app:connectedDebugAndroidTest`

---

## 9. 可直接复制给 AI 的执行指令

```text
你是 Android Compose 功能实现 Agent。执行批次：<B0/B1/B2/B3>。

目标：
将 FlashCapsulePrototypeDemoScreen 从静态演示改为真实“悬浮侧滑信息面板”，
接入 flash_capsules + capsule_reminders 数据与现有详情/提醒流程。

强约束：
1) 保持悬浮无全屏背景（透明根层）。
2) 保持“默认展开面板 + 可收起把手”的交互节奏。
3) 不破坏现有 FlashNoteOverlayActivity 输入流程。
4) 不实现云同步，不替换语音识别引擎。
5) 每次交付必须附带 Changed Files / Why / Verification / Risks。

验收必过：
- 编译、lint、单测通过。
- 演示页无硬编码假数据。
- 待办和提醒信息可见且可刷新。

输出格式：
- Batch
- Changed Files
- Why
- Verification
- Residual Risks
- Rollback Point
```

---

## 10. 建议执行顺序

1. 先做 B0（数据聚合）并冻结接口。
2. 再做 B1（UI 真实化）验证体验。
3. 最后做 B2（悬浮流程接入）并执行 B3 回归。

此顺序可以最大程度降低“UI 完成但数据不稳定”与“流程接入后难以回退”的风险。

---

## 11. 多 Auto Agent 运行编排（执行版）

### 11.1 Agent 编组与文件锁

| Agent | 职责 | 核心输入 | 交付输出 | 文件锁（独占写） |
|---|---|---|---|---|
| Data Agent | B0 数据聚合与排序 | `CapsuleRepository`、`ReminderDao` | 聚合 Flow、DAO 查询、排序过滤单测 | `feature/capsule/data/local/ReminderDao.kt`、`feature/capsule/data/ReminderRepository.kt`、聚合仓库新增文件 |
| UI Agent | B1 原型页真实化 | Data 冻结 API | 去硬编码数据、默认展开 UI、透明根层 | `feature/flashnote/ui/FlashCapsulePrototypeDemoScreen.kt`、`FlashCapsuleOverlayDemoViewModel.kt` |
| Flow Agent | B2 Overlay 流程接入 | B1 运行态、模式枚举 | 信息面板/输入面板模式切换，不回归旧流程 | `trigger/service/overlay/CapsuleOverlayController.kt`、设置相关文件 |
| QA Agent | B3 质量门禁 | B0-B2 产物 | 单测/Compose/UI 回归报告 | `app/src/test/**`、`app/src/androidTest/**` |
| Integrator Agent | 合流与接口冻结 | 各 Agent 变更 | 冲突处理、DI/Nav 接线、门禁命令全绿 | `app/navigation/AppNavHost.kt`、应用级装配文件 |

### 11.2 批次并行规则

1. **B0（Data）先行独占**：完成后发布“API 冻结清单”。
2. **B1 并行（UI + Integrator）**：UI 专注页面，Integrator 专注注入与接线。
3. **B2（Flow）在 B1 可运行后接入**：必要时与 B1 尾段并行，但不得改动 Data 锁区。
4. **B3（QA）穿插+收口**：B0 后即可写数据单测，B2 后执行全量回归。

### 11.3 每个 Agent 交付模板（强制）

```text
[DELIVERABLE]
- Batch: <B0/B1/B2/B3>
- Changed Files: <列表>
- Why: <改造目标>
- Verification: <命令 + 结果摘要>
- Residual Risks: <剩余风险>
- Rollback Point: <回滚锚点>
```

### 11.4 运行节奏与阻塞升级

- 每日两次站会：10:00、17:00（进度/KPI/阻塞/是否改并行策略）。
- 30 分钟无法自解的阻塞，升级给 Integrator。
- 影响主链路的阻塞（崩溃、数据错乱、Overlay 不可用）直接升级 Supervisor，暂停新并行任务，优先修复。

---

## 12. Premium 监督与审查（新增强制章节）

### 12.1 监督组织

- **Supervisor**：范围与 Gate 口径负责人；签署放行。
- **Design Reviewer**：视觉一致性与交互节奏审查。
- **Architecture Reviewer**：数据流、状态机、生命周期与并发边界审查。
- **QA Reviewer**：测试覆盖与缺陷分级审查。
- **Release Reviewer**：可发布性、回滚与灰度策略审查。

### 12.2 Gate 机制

#### Gate-1（批次合入前）

- `assembleDebug`、`lintDebug`、`testDebugUnitTest` 全通过。
- 本批次 DoD 100% 达成。
- 至少 1 名功能审查 + 1 名质量审查通过。
- 不违反强约束（无全屏背景、无语音引擎替换、无同步语义改动）。

#### Gate-2（全量放行前）

- 核心链路全绿：长按快速入口 -> 默认展开 -> 收起/再展开 -> 打开详情 -> 返回。
- 真实数据链路全绿：待办/提醒刷新、删除/提醒状态变化可见。
- P0 缺陷 = 0，P1 缺陷 <= 1 且有明确修复计划。
- 回滚点可用（最近稳定构建可回退）。

### 12.3 Premium 审计清单（执行最小集）

- 视觉一致：颜色/圆角/阴影/排版/深色模式对齐。
- 交互一致：默认展开、收起把手、手势冲突与误触可控。
- 可靠性：旋转/切后台/权限异常/空数据不崩溃。
- 可测性：聚合逻辑可单测、关键节点可自动化定位。
- 可发布性：无新增高风险权限行为，发布说明与已知风险清晰。

### 12.4 不通过处理流程

1. Gate 不通过 -> 冻结新功能合入。
2. 判定是否热修（24h 内可修）或回滚。
3. 热修后必须复审（QA + Architecture + Supervisor）。
4. 复审通过后恢复并行节奏。
