# 闪念胶囊 UI 重构计划（AI 执行版）

> 文档版本：v1.0  
> 创建日期：2026/04/12  
> 状态：可执行

---

## 1. 目标与范围

### 1.1 目标

基于 `docs/闪念胶囊功能prd`，将当前 Android 端闪念胶囊 UI 重构为“可维护、可测试、可渐进迭代”的实现，确保：

- 快速输入、列表、详情、回收站、转便签主路径 UI 一致。
- UI 状态由 ViewModel 单向驱动，避免页面内散落业务逻辑。
- 颜色、间距、字号、动效等设计规范可复用（Token 化）。
- 每个批次可被独立 AI Agent 执行并验收。

### 1.2 本计划范围（In）

- Android Compose UI 重构（不含 iOS）。
- `feature/flashnote/ui` 与 `feature/capsule/ui` 页面结构统一。
- 交互状态机重构（录音态、暂停态、保存态、空态、错误态）。
- UI 组件抽象（卡片、颜色选择器、录音按钮、快捷操作栏、空状态）。
- UI 层测试补齐（ViewModel 单测 + Compose 关键路径测试）。

### 1.3 不在本计划（Out）

- 真实云同步链路（`SyncWorker`、冲突解决、远端 API）。
- 完整语音引擎替换（仅对现有 `VoiceRecognitionManager` 做 UI 接口适配）。
- 跨平台视觉完全一致（仅保证 Android 内一致性）。

---

## 2. PRD 对齐基线

本计划必须对齐以下 PRD 文档（按优先级）：

1. `06.ui-design.md`（页面结构、组件设计、视觉规范）
2. `01.quick-input.md`（快速输入状态流与交互）
3. `02.capsule-management.md`（列表、详情、筛选、回收站）
4. `05.user-stories.md`（核心场景与异常处理）
5. `08.test-strategy.md`（测试口径）

必须落地的高优先 UI 约束：

- 6 色语义体系（统一枚举与展示顺序）。
- 胶囊卡片左侧颜色指示条、标题摘要、时间/状态信息。
- 录音按钮状态（默认/录音中/暂停/禁用）与反馈动效。
- 录音流程状态切换（等待 -> 录音 -> 暂停 -> 保存）。
- 列表分组与筛选交互（至少支持“全部 + 单色筛选”）。

---

## 3. 当前代码改造入口（Android）

### 3.1 重点页面与状态文件

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteListScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleOverlayContent.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleQuickInputUi.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/CapsuleDetailScreen.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/CapsuleDetailViewModel.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/CapsuleTrashScreen.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/CapsuleTrashViewModel.kt`

### 3.2 建议新增目录

- `app/src/main/java/com/example/minddump/feature/capsule/ui/components/`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/theme/`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/state/`

---

## 4. 执行规则（强制）

### 4.1 单批次闭环规则

每个批次必须独立完成：

1. UI/状态代码实现
2. 最小测试补齐
3. 编译与 lint 验证
4. 自检记录（改动文件 + 风险 + 未完成项）

### 4.2 AUTO / OUT 描述规则

凡“自动行为”必须在任务说明包含：

```text
[AUTO]
- Trigger: <自动触发时机>
- Condition: <前置条件>

[OUT]
- UI: <界面可观察变化>
- Persist: <状态/数据变化>
- Test: <验证方式>
```

### 4.3 统一验收命令

每批次结束必须执行：

- `./gradlew :app:assembleDebug`
- `./gradlew :app:lintDebug`
- `./gradlew :app:testDebugUnitTest`

若涉及 UI 自动化，再执行：

- `./gradlew :app:connectedDebugAndroidTest`

---

## 5. 分批重构计划（可直接派发 AI）

### 批次 U0：建立 UI Token 与组件边界（P0）

**目标**：先统一视觉语义，避免后续页面重复造样式。

**任务**：

- 建立胶囊颜色 Token（6 色 + 状态色）。
- 建立字体/间距/圆角常量（最小可用集合）。
- 新建组件接口骨架：`CapsuleCard`、`CapsuleColorPicker`、`RecordButton`。
- 将现有硬编码颜色替换为 Token 引用（仅改 UI 层）。

**建议文件**：

- `feature/capsule/ui/theme/CapsuleColorTokens.kt`
- `feature/capsule/ui/theme/CapsuleDimens.kt`
- `feature/capsule/ui/components/CapsuleCard.kt`
- `feature/capsule/ui/components/CapsuleColorPicker.kt`
- `feature/capsule/ui/components/RecordButton.kt`

**验收**：

- 不影响现有业务功能。
- 主要页面无硬编码主题色（允许极少过渡 TODO）。

---

### 批次 U1：快速输入页重构（P0）

**目标**：对齐 `01.quick-input.md` 的输入主流程和状态表现。

**任务**：

- 将快速输入页面重构为 `State + Event + Effect` 结构。
- 统一语音输入与键盘输入切换逻辑。
- 接入颜色选择器组件（单选，默认色明确）。
- 增加保存中、保存成功、保存失败状态反馈。

**[AUTO/OUT]**

```text
[AUTO]
- Trigger: 语音松手或超时
- Condition: 当前状态为 Recording

[OUT]
- UI: 自动进入 Recognizing/Paused，并展示可编辑文本
- Persist: 保存动作触发后写入本地胶囊
- Test: ViewModel 状态流转测试 + UI 点击路径测试
```

**建议文件**：

- `feature/flashnote/ui/CapsuleQuickInputUi.kt`
- `feature/flashnote/ui/FlashNoteScreen.kt`
- `feature/flashnote/ui/FlashNoteViewModel.kt`

**验收**：

- 文本输入、语音输入都能走通保存闭环。
- 空内容保存有明确拦截提示。

---

### 批次 U2：胶囊列表页重构（P0）

**目标**：对齐 `02.capsule-management.md` 的列表和筛选交互。

**任务**：

- 列表卡片改为统一 `CapsuleCard`。
- 接入颜色筛选条（全部 + 6 色，单选）。
- 列表支持空态、加载态、错误态。
- 统一摘要截断与时间展示策略。

**[AUTO/OUT]**

```text
[AUTO]
- Trigger: 用户切换筛选颜色
- Condition: 列表已有数据

[OUT]
- UI: 列表即时刷新，仅展示命中色
- Persist: 筛选条件写入 UI state（非数据库）
- Test: 筛选状态恢复与列表渲染断言
```

**建议文件**：

- `feature/flashnote/ui/FlashNoteListScreen.kt`
- `feature/flashnote/ui/FlashNoteViewModel.kt`
- `feature/capsule/ui/components/CapsuleFilterBar.kt`

**验收**：

- 颜色筛选即时生效。
- 1000 条本地数据下可滚动且无明显卡顿。

---

### 批次 U3：详情/编辑页重构（P1）

**目标**：对齐详情编辑布局与操作入口，减少页面状态分叉。

**任务**：

- 重构详情页信息区（内容、标签、颜色、时间信息）。
- 合并编辑模式与查看模式的共享组件。
- 对接“转便签”“设置提醒”“删除”等操作入口（先保留既有业务调用）。
- 加入复制/分享等轻交互反馈（如已有能力则统一样式）。

**建议文件**：

- `feature/capsule/ui/CapsuleDetailScreen.kt`
- `feature/capsule/ui/CapsuleDetailViewModel.kt`
- `feature/capsule/ui/components/CapsuleMetadataSection.kt`

**验收**：

- 编辑后可回写并回显。
- 删除入口交互一致（确认后进入回收站流程）。

---

### 批次 U4：回收站与恢复页重构（P1）

**目标**：对齐回收站信息架构与恢复操作反馈。

**任务**：

- 统一回收站列表项样式（与主列表同一组件体系）。
- 增加“30天后自动删除”提示区块。
- 明确恢复与清空操作的确认反馈。

**[AUTO/OUT]**

```text
[AUTO]
- Trigger: 用户点击恢复
- Condition: 条目处于 deleted 状态

[OUT]
- UI: 条目从回收站列表消失并在主列表可见
- Persist: isDeleted=false, deletedAt=null
- Test: 回收站恢复流程集成测试
```

**建议文件**：

- `feature/capsule/ui/CapsuleTrashScreen.kt`
- `feature/capsule/ui/CapsuleTrashViewModel.kt`

**验收**：

- 恢复路径稳定，状态可回查。
- 回收站空态文案与引导齐全。

---

### 批次 U5：Overlay 与入口体验统一（P1）

**目标**：统一悬浮输入入口与主页面输入体验，降低认知割裂。

**任务**：

- 对齐 `CapsuleOverlayContent` 与快速输入页的组件风格与状态命名。
- 统一入口触发后的默认状态（默认颜色、默认输入模式）。
- 补齐异常态 UI（权限不足、麦克风占用、保存失败）。

**建议文件**：

- `feature/flashnote/ui/CapsuleOverlayContent.kt`
- `feature/flashnote/ui/CapsuleOverlayUiState.kt`
- `feature/flashnote/ui/FlashNoteOverlayActivity.kt`

**验收**：

- Overlay 与主页面核心交互一致。
- 常见错误场景均有可读反馈和可恢复动作。

---

### 批次 U6：UI 质量闸门（P0）

**目标**：为后续 AI 继续改造建立稳定回归基线。

**任务**：

- 补齐关键 ViewModel 状态流转单测。
- 补齐 3 条 Compose 冒烟测试：
  - 快速输入保存
  - 列表筛选
  - 回收站恢复
- 统一 Snapshot/语义节点命名规范（便于后续 AI 复用）。

**验收**：

- 新增测试稳定通过。
- lint 无新增阻塞错误。

---

## 6. AI Agent 并行分工建议

- Agent A：Token 与通用组件（U0）
- Agent B：快速输入与 Overlay（U1 + U5）
- Agent C：列表与筛选（U2）
- Agent D：详情与回收站（U3 + U4）
- Agent E：测试与质量闸门（U6）

并行规则：

- 先合入 U0，再并行 U1/U2/U3/U4/U5。
- U6 必须在所有 UI 功能批次之后执行。
- 公共组件命名由 Agent A 统一裁决，其他 Agent 不改语义。

---

## 7. AI 执行 Prompt 模板（可直接复制）

```text
你是 Android Compose 重构 Agent，请执行批次：<U1/U2/...>。

约束：
1) 严格遵守 docs/闪念胶囊功能prd 的 UI 与交互要求。
2) 仅在现有架构内重构，不引入云同步实现。
3) 优先复用 feature/capsule/ui/components 与 theme token。
4) 每次提交必须包含：代码改动、测试改动、验收命令结果摘要。

输出格式：
- Changed Files
- Why
- AUTO/OUT Check
- Verification
- Residual Risks
```

---

## 8. 完成定义（UI Refactor DoD）

满足以下条件即可判定 UI 重构阶段完成：

- 快速输入、列表、详情、回收站、Overlay 交互统一且可用。
- UI 颜色/间距/字号关键规范已 Token 化，不再散落硬编码。
- 关键状态流转具备自动化测试覆盖。
- lint 与单测通过，无阻塞级问题。
- 文档化保留每个自动行为的 AUTO/OUT 验收记录。

---

## 9. 交付物清单

- 本文档：`UI重构计划-AI执行版.md`
- （建议）执行记录：`UI重构执行记录.md`
- （建议）测试报告：`UI重构测试报告.md`

