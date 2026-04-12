# 闪念胶囊 UI 重构计划（锤子风格对齐｜多 Agent｜Premium 审查版）

> 文档版本：v2.0  
> 创建日期：2026/04/12  
> 状态：可直接执行  
> 关联文档：`UI重构计划-AI执行版.md`

---

## 0. 执行摘要

本计划用于将当前 Android 端闪念胶囊 UI，重构为与“锤子闪念胶囊”一致的展示体验和交互节奏（强调风格对齐，不做品牌资产复刻）。

本版重点新增：

- 更细化的目标视觉和交互规范（可工程化）。
- 面向 AI 的任务 ID、依赖关系、交付物和验收项。
- 多 Auto Agent 并行执行机制（角色、文件锁、合并顺序、冲突处理）。
- Premium 监督与审查计划（双层 Gate + 审计 + 回滚）。

---

## 1. 目标与边界

### 1.1 核心目标

1. 将现有“表单化输入 UI”升级为“胶囊条 + 边缘队列 + 轻量滑出”的风格。
2. 统一应用内快速输入、Overlay 悬浮输入、列表卡片、详情/回收站视觉语义。
3. 建立可复用 Design Tokens，消除 UI 魔法值和风格分叉。
4. 保持现有业务逻辑不回退，UI 重构可分批发布与回滚。

### 1.2 风格对齐原则（必须）

- 对齐“体验模式”，不复刻第三方专有图标、插画、品牌文案或精确色值。
- 统一“胶囊感”核心特征：贴边入口、胶囊条、轻动效、强状态反馈。
- 视觉规范全部以本项目自有 Token 命名实现。

### 1.3 范围（In）

- Android Compose UI 层及与 UI 强相关的状态模型。
- `feature/flashnote/ui` + `feature/capsule/ui` + Overlay 入口层。
- 组件抽象、主题 Token、动效规范、测试规范、审查流程。

### 1.4 非范围（Out）

- 云同步/冲突解决真实链路。
- 语音引擎替换，仅做 UI 与状态映射。
- 跨平台像素级一致，仅保证 Android 端统一。

---

## 2. 当前差距与改造方向

### 2.1 当前主要差距

- 形态：当前以大卡片/表单为主，不是胶囊条队列形态。
- 位置：Overlay 偏顶部/右上，不符合“边缘滑出+轻遮挡”心智。
- 动效：不同入口动效不一致，入场/退场节奏分裂。
- 组件：存在 Demo 风格与正式页面风格并行，设计语义不统一。
- 交互：滑动关闭、边缘触发、录音态反馈不完整或不一致。

### 2.2 目标体验（重构后）

- 入口：边缘把手或轻触点触发胶囊面板。
- 输入：文本与语音双路径统一状态机。
- 列表：胶囊条紧凑呈现，语义色标统一。
- 动效：统一时长、曲线、层级反馈。
- 异常：权限、保存失败、空态都有可恢复动作。

---

## 3. 目标 UI 规范（工程化）

## 3.1 结构规范

- Overlay 面板默认贴边显示，避免遮挡核心内容区。
- 胶囊条结构固定：`色标 | 主文 | 元信息/状态`。
- 输入区与列表区视觉分层，保持高频录入操作的可达性。

## 3.2 视觉规范

- 形状：胶囊条使用大圆角（pill），面板使用中大圆角。
- 阴影：低透明扩散阴影，拖拽/选中时轻增强。
- 颜色：语义色（类型）与状态色（录音/错误/处理中）分离。
- 排版：正文优先，元信息降权；标题标签最小化。

## 3.3 动效规范

- 入场：200-320ms，减速曲线，边缘滑入+透明度联动。
- 列表增删：淡入淡出 + 位移/高度收缩。
- 交互反馈：点击反馈 <150ms，录音状态用持续脉冲。

## 3.4 交互规范

- 点击胶囊条：展开/收起详情。
- 长按胶囊条：进入管理态（多选/拖拽扩展位）。
- 录音按钮：默认/录音中/暂停/禁用四态必须可辨识。
- 异常态：必须提供“重试/前往设置/取消”之一。

---

## 4. Design Tokens 计划（必须先行）

以下 Token 必须在首批完成，并作为后续唯一引用来源。

### 4.1 色彩

- `color.background.canvas`
- `color.surface.panel`
- `color.surface.card`
- `color.surface.input`
- `color.intent.{memo,idea,todo,urgent,share,default}`
- `color.state.{recording,processing,error,success}`
- `color.text.{primary,secondary,disabled}`
- `color.border.{subtle,focus}`

### 4.2 尺寸与形状

- `size.touchMin`
- `size.capsuleMinHeight`
- `size.colorStripeWidth`
- `shape.capsule`
- `shape.panel`

### 4.3 排版与动效

- `textStyle.capsuleTitle`
- `textStyle.capsuleMeta`
- `textStyle.input`
- `motion.duration.{fast,medium,slow}`
- `motion.easing.{standard,decelerate,emphasized}`

---

## 5. 文件级改造范围（按优先级）

### P0（必须优先）

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleOverlayContent.kt`
- `app/src/main/java/com/example/minddump/trigger/service/overlay/CapsuleOverlayController.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/theme/CapsuleUiTokens.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/components/CapsuleUiComponents.kt`

### P1（核心路径）

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteListScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleOverlayUiState.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteOverlayActivity.kt`

### P2（一致性和清理）

- `app/src/main/java/com/example/minddump/feature/capsule/ui/CapsuleDetailScreen.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/CapsuleTrashScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashCapsulePrototypeDemoScreen.kt`

---

## 6. 多 Auto Agent 并行执行计划

## 6.1 Agent 编组

- Agent A（Design System）：Token + 组件底座 + 主题映射。
- Agent B（Input & Overlay）：快速输入 + Overlay 面板 + 录音态 UI。
- Agent C（List）：胶囊列表 + 筛选条 + 空/错/加载态。
- Agent D（Detail & Trash）：详情、编辑、回收站。
- Agent E（QA）：单测、Compose 测试、lint、验收报告。
- Agent F（Integrator）：合并冲突处理、样式一致性校正、发布说明。

## 6.2 并行顺序（硬约束）

1. A 先行完成并合入（Token 和通用组件冻结）。
2. B/C/D 并行开发，不允许修改 A 冻结接口签名。
3. E 在 B/C/D 每批完成后执行局部 Gate，最后执行全量 Gate。
4. F 最后合流并生成最终审计报告。

## 6.3 文件锁规则

- Token 文件锁：仅 A 可改。
- `FlashNoteViewModel` 锁：B/C 分时段合并，不并发直改主分支。
- Overlay 入口锁：仅 B 可改 `CapsuleOverlayController`。
- 测试锁：E 可新增测试，不可改业务逻辑（除编译修复）。

## 6.4 任务交付模板（每个 Agent 必须）

```text
[DELIVERABLE]
- Batch: <B0/B1/...>
- Changed Files: <列表>
- Why: <改造意图>
- AUTO/OUT: <自动行为验证>
- Verification: <命令与结果>
- Residual Risks: <剩余风险>
- Rollback Point: <回滚锚点>
```

---

## 7. 分阶段执行清单（AI 可直接派发）

### B0：基线冻结与 Token 落地（Owner: A）

**任务**

- 建立完整 Token 数据结构和明暗主题映射。
- 抽取 `CapsuleCard`、`CapsuleInputBar`、`CapsuleRecordButton` 基础组件。
- 清理关键页面硬编码颜色/间距。

**验收**

- 编译通过；核心页面无新增硬编码主题值（允许少量 TODO 标记）。

---

### B1：快速输入胶囊化（Owner: B）

**任务**

- 将 `FlashNoteScreen` 输入区改为胶囊风格输入容器。
- 统一录音状态 UI 与文本输入 UI 的切换。
- 保存中/失败/成功反馈统一。

**AUTO/OUT**

```text
[AUTO]
- Trigger: 录音结束或手动停止
- Condition: state == Recording
[OUT]
- UI: 自动切到可编辑文本态并保留识别结果
- Persist: 保存后新增胶囊记录
- Test: VM 状态流转 + Compose 点击链路
```

---

### B2：Overlay 对齐改造（Owner: B）

**任务**

- 调整 Overlay 定位与面板尺寸，统一边缘滑入体验。
- 统一 `FlashNoteScreen` 与 `CapsuleOverlayContent` 动效与状态文案。
- 补齐权限异常态展示与恢复按钮。

**验收**

- 两种入口（Activity Overlay / Service Overlay）视觉与动效一致。

---

### B3：列表胶囊化与筛选（Owner: C）

**任务**

- 列表项改为统一胶囊卡片结构。
- 筛选条统一语义色顺序与可访问描述。
- 实现空态、加载态、错误态统一模板。

**验收**

- 筛选实时生效；1000 条本地数据滚动无明显卡顿。

---

### B4：详情与回收站一致性（Owner: D）

**任务**

- 详情页结构改造，统一字体层级和操作区布局。
- 回收站样式与主列表同体系。
- 恢复/清空操作反馈一致。

**验收**

- 编辑回写稳定；回收站恢复链路无状态错乱。

---

### B5：测试与门禁（Owner: E）

**任务**

- ViewModel 状态机测试补齐。
- Compose 冒烟测试至少 5 条：
  - 快速输入保存
  - Overlay 打开与关闭
  - 列表筛选
  - 详情编辑回写
  - 回收站恢复
- 建立语义节点命名规范并落文档。

**验收**

- `assembleDebug`、`lintDebug`、`testDebugUnitTest` 全通过。

---

### B6：整合与发布审计（Owner: F）

**任务**

- 合流所有分支并解决样式冲突。
- 运行全量验证并产出 Premium 审计报告。
- 输出上线建议与风险清单。

**验收**

- 达成第 10 章 DoD，且 Premium Gate 全部通过。

---

## 8. Premium 监督与审查计划（重点）

## 8.1 审查组织

- Premium Supervisor（总负责人）：把控范围、质量、节奏、风险签署。
- Design Reviewer：审查视觉一致性和交互节奏。
- Architecture Reviewer：审查组件边界与状态模型合理性。
- QA Reviewer：审查测试覆盖、lint、回归风险。
- Release Reviewer：审查回滚预案和上线安全性。

## 8.2 双层 Gate 机制

### Gate-1（批次级）

每个批次合入前必须满足：

- 代码检查通过（编译 + lint + 单测）。
- 批次验收清单通过率 100%。
- 至少 1 名 Reviewer 完成功能审查 + 1 名 Reviewer 完成质量审查。

### Gate-2（阶段级）

全量合流后必须满足：

- 视觉一致性抽检通过（输入、Overlay、列表、详情、回收站）。
- 关键状态机路径 0 阻塞缺陷。
- 可回滚点验证通过（最近两批可一键回退）。
- 审计报告签字（Supervisor + QA Reviewer）。

## 8.3 Premium 审查清单（强制）

- 一致性：颜色语义、组件结构、文案语气、动效曲线一致。
- 可靠性：异常态有恢复动作，未出现“死按钮/无反馈”。
- 可维护性：无新魔法值扩散，复用组件占比提升。
- 可测性：关键路径均可自动化验证。
- 可发布性：存在明确回滚锚点与发布说明。

## 8.4 审计频率

- 每个批次结束：一次轻审计（10-20 分钟）。
- 每完成两个批次：一次中审计（含风险复盘）。
- 最终合流：一次重审计（全量 Gate-2）。

---

## 9. 风险、回滚与应急

### 9.1 主要风险

- 并行改动冲突导致样式回退或状态机分叉。
- Overlay 与主输入路径行为不一致。
- 录音权限异常路径遗漏，导致体验中断。
- Token 不完整导致后续又出现硬编码。

### 9.2 回滚策略

- 每个批次必须记录 `Rollback Point`（可独立撤回）。
- B0/B1/B2 为高风险批次，要求单独可回滚标签。
- 若 Gate-2 失败，优先回滚最近问题批次而非整体回退。

### 9.3 应急策略

- 发现 P0 缺陷：暂停新批次，先 hotfix 当前批次。
- lint 阻塞：由 E 统一修复后再放行。
- 视觉重大偏差：由 Design Reviewer 直接阻断合入。

---

## 10. 完成定义（DoD）

当且仅当以下全部满足，判定本次 UI 重构完成：

- 快速输入、Overlay、列表、详情、回收站视觉与交互统一。
- 目标胶囊风格特征（贴边入口、胶囊条、轻动效、状态反馈）已落地。
- Token 体系可覆盖核心页面，不再依赖散落硬编码。
- 自动化验证与手工抽检均通过。
- Premium Gate-1 与 Gate-2 全量通过，并完成审计记录。

---

## 11. 验收命令与记录规范

每批次至少执行：

- `./gradlew :app:assembleDebug`
- `./gradlew :app:lintDebug`
- `./gradlew :app:testDebugUnitTest`

如涉及 UI 自动化或关键交互回归，补充：

- `./gradlew :app:connectedDebugAndroidTest`

记录模板建议写入：`UI重构执行记录.md` 与 `UI重构测试报告.md`。

---

## 12. 下一步 AI 执行指令（可直接复制）

```text
你是 Android Compose UI 重构 Agent，执行批次：<B0/B1/B2/B3/B4/B5/B6>。

目标：
将当前 UI 改造为“胶囊条 + 边缘滑出 + 轻动效 + 统一状态反馈”的风格，
并严格复用 Design Tokens。

强约束：
1) 不实现云同步，不替换语音引擎。
2) 不引入第三方品牌资产，使用项目自有 Token 与文案。
3) 每次交付必须包含 [DELIVERABLE] 模板字段。
4) 必须跑编译、lint、单测；必要时跑 connectedTest。
5) 遇到阻塞错误先修复再继续，不允许跳过质量门禁。

输出格式：
- Changed Files
- Why
- AUTO/OUT Check
- Verification
- Residual Risks
- Rollback Point
```

---

## 13. 交付物清单

- 本文档：`UI重构计划-锤子闪念胶囊对齐-多Agent-Premium版.md`
- 执行记录：`UI重构执行记录.md`
- 测试报告：`UI重构测试报告.md`
- Premium 审计报告：`UI重构Premium审计报告.md`

