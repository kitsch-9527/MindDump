# 闪念胶囊 AI 代码生成计划（Phase 1：无同步）

> 文档版本：v1.0  
> 创建日期：2026/04/12  
> 状态：可执行

---

## 1. 目标与范围

### 1.1 目标

本计划用于指导 AI 代理分批生成 Android 代码，完成闪念胶囊当前阶段可上线的本地能力，确保：

- 3 秒内完成一次胶囊记录（语音或键盘）。
- 本地数据可靠保存、可查询、可编辑、可删除与恢复。
- 提醒能力可用（定时提醒 + 通知交互 + 开机恢复）。
- 架构与现有实现文档一致（Clean Architecture + MVVM + Room + Hilt + Compose）。

### 1.2 当前阶段范围（In）

- 快速输入模块（语音、文本、颜色、保存）。
- 胶囊管理模块（列表、详情、编辑、删除、回收站、搜索）。
- 通知提醒模块（Reminder、AlarmManager、Notification、Receiver、DND）。
- 本地数据库与仓储层（Room + Repository + UseCase）。
- 测试（单元测试 + 关键 UI 测试 + 集成冒烟）。

### 1.3 当前阶段不做（Out）

- 数据同步模块完整实现（Remote API、SyncManager、SyncQueue、Worker、冲突解决、VersionVector）。
- 多设备云端同步。
- 网络恢复后自动同步到服务端或便签系统。

> 说明：为降低二次改造成本，数据库可保留最小同步占位字段，但不得实现真实同步流程。

---

## 2. 统一术语与生成规则（含 auto/out）

### 2.1 术语分层

- 业务语义使用中文：自动保存、自动转写、自动停止、自动重试（本地范围）。
- Android/SDK API 保留英文：`setAutoCancel(true)`、`AlarmManager`、`SpeechRecognizer`。
- 动效术语 `ease-out` 仅用于 UI 动画，不映射为业务逻辑。

### 2.2 auto 场景的 out 规则（强制）

凡是 AI 生成代码中涉及“自动触发”的需求，任务描述必须同时给出 `AUTO` 与 `OUT` 两部分：

- `AUTO`：触发条件与触发时机（When / Condition）。
- `OUT`：可观察结果（Result / Side Effect / 验收点）。

模板如下：

```text
[AUTO]
- Trigger: <何时自动触发>
- Condition: <触发前置条件>

[OUT]
- Persist: <写入了哪些本地数据>
- UI: <界面/通知变化>
- Log/Test: <如何验证该自动行为生效>
```

示例（通知点击自动消失）：

```text
[AUTO]
- Trigger: 用户点击提醒通知
- Condition: 通知 action=OPEN

[OUT]
- Persist: reminder.status 更新为 triggered/dismissed（按业务分支）
- UI: 通知从状态栏移除（setAutoCancel 生效）
- Log/Test: Notification UI test 验证点击后不存在该通知
```

---

## 3. AI 代码生成总策略

### 3.1 分批生成原则

- 每批只做一个模块内的“闭环能力”（数据层 + 领域层 + UI 入口）。
- 每批生成后必须执行：编译 -> 单测 -> 关键路径手测清单。
- 不跨批引入新架构；优先复用已有目录与命名。
- 对于未实现能力，生成显式占位接口与 `TODO(scope)` 注释，禁止隐式忽略。

### 3.2 代码组织约束

- 目录建议：
  - `modules/quickinput/`
  - `modules/capsule/`
  - `modules/notification/`
  - `shared/`、`core/`、`di/`
- 分层边界：
  - UI 不直接访问 DAO。
  - Repository 负责数据源协调。
  - UseCase 只承载业务动作，不包含 Android 组件细节。

### 3.3 同步占位策略（不实现同步）

- 可保留字段：`syncStatus`（默认 `LOCAL_ONLY`）、`noteId`（nullable）。
- 不生成：`SyncWorker`、`SyncQueue`、`RemoteDataSource`、冲突解决器。
- 任何“稍后同步”文案改为：“已本地保存，后续版本支持跨设备同步”。

---

## 4. 执行批次（可直接派发子 Agent）

### 批次 A：工程与基座（P0）

### 目标

搭建可编译的分层骨架与基础依赖，保证后续批次可并行。

### 任务

- 建立模块目录、基础包结构、DI 入口。
- 定义核心实体：`FlashCapsule`、`Reminder`、`CapsuleType`、`InputMethod`。
- 建立 Room 基础：Entity、DAO、Database、TypeConverter。
- 初始化 Repository 接口与最小实现（本地）。

### 验收

- `./gradlew assembleDebug` 通过。
- Room schema 可导出。
- 最小插入/查询单测通过。

---

### 批次 B：快速输入（P0）

### 目标

完成语音/文本输入到本地胶囊保存闭环。

### 任务

- `VoiceRecognitionManager`：开始、停止、取消、错误回调、资源释放。
- `QuickInputViewModel`：状态机、输入事件、保存逻辑、颜色选择。
- `QuickInputScreen`：输入区、颜色选择器、保存/取消、最近记录。
- `SaveCapsuleUseCase` 接入 Repository。

### AUTO/OUT 约束

- AUTO：语音超时自动停止；松手自动结束录音。
- OUT：保存后本地可查；UI 给出成功反馈；日志可追踪状态切换。

### 验收

- 语音与文本路径均能写入数据库。
- 保存耗时满足 `<100ms`（本地场景）。
- 关键 ViewModel 单测覆盖状态流转。

---

### 批次 C：胶囊管理（P0）

### 目标

完成“列表 -> 详情 -> 编辑 -> 删除/恢复”完整管理能力。

### 任务

- 列表页：按时间分组、颜色筛选、关键词搜索（先 LIKE，可留 FTS 扩展点）。
- 详情页：展示内容、来源、创建时间、提醒信息。
- 编辑页：内容编辑、颜色修改、保存回写。
- 回收站：软删除、恢复、清空过期项（本地）。

### AUTO/OUT 约束

- AUTO：标题自动截断生成摘要（如有）。
- OUT：列表即时刷新；删除后进入回收站；恢复后回到主列表。

### 验收

- CRUD 行为可稳定复现。
- 搜索响应 `<200ms`（1000 条数据下目标）。
- 关键 DAO / Repository 测试通过。

---

### 批次 D：通知提醒（P1）

### 目标

完成本地提醒调度和通知交互，不依赖同步。

### 任务

- 提醒数据模型与 DAO。
- `ReminderScheduler`（`setExactAndAllowWhileIdle` + 权限处理）。
- `ReminderBroadcastReceiver`、`BootCompletedReceiver`。
- `NotificationHelper` + Channel + Action（查看/稍后/完成）。
- DND 配置与规则（含红色胶囊例外策略，按现有文档实现）。

### AUTO/OUT 约束

- AUTO：到点自动触发通知；重启后自动恢复提醒。
- OUT：通知可见且可操作；点击后按 `setAutoCancel` 从状态栏移除；提醒状态正确落库。

### 验收

- API 26~34 主路径可运行。
- 关键权限缺失时有降级与引导。
- Receiver/调度相关测试与手测清单通过。

---

### 批次 E：质量闸门（P0）

### 目标

保障 AI 生成代码可持续迭代，不因回归导致不可用。

### 任务

- 单元测试：UseCase、Repository、ViewModel。
- UI 冒烟：快速输入、列表管理、提醒触发。
- 静态检查：ktlint/detekt（按项目当前配置）。
- 性能抽样：保存耗时、列表加载耗时。

### 验收

- 测试通过率达到阶段目标。
- 无阻塞级 lint 错误。
- 形成最小回归测试清单并纳入 PR 模板。

### 批次 E 执行后续（异常修复分派）

若批次 E 首次执行存在阻塞异常，按以下顺序派发下阶段 AI：

1. E-1（P0）：通知权限与异常兜底（`MissingPermission`）。
2. E-2（P0）：`NewApi` 兼容修复（`java.time` / `mainExecutor`）。
3. E-3（P0）：Compose 资源读取规范化（`stringResource` 替代 `context.getString`）。
4. E-4（P1）：废弃 API 替换与设备冒烟补测（Tile `PendingIntent` 方案）。
5. E-5（P2）：非阻塞告警治理与技术债登记。

执行门禁：

- 每完成一个子批次必须重跑：`./gradlew :app:lintDebug`。
- 全部 P0 清零后再跑：`./gradlew :app:connectedDebugAndroidTest`（需设备/模拟器）。
- 仅当 lint Error=0 时允许进入下一功能批次。

---

## 5. 子 Agent 分工建议（并行执行）

- Agent 1（Data/Core）：Entity/DAO/Repository/UseCase。
- Agent 2（QuickInput UI）：语音输入与页面交互。
- Agent 3（Capsule UI）：列表、详情、编辑、回收站。
- Agent 4（Notification）：调度、通知、Receiver、权限。
- Agent 5（QA）：测试脚本、冒烟清单、性能采样。

协作约束：

- 统一模型定义由 Agent 1 先落主分支。
- 其他 Agent 仅依赖稳定接口，不改公共模型语义。
- 合并前统一执行质量闸门。

---

## 6. 风险与回避策略

- 风险：同步需求被误实现导致范围失控。  
  策略：PR 模板加入“是否新增同步链路”核对项，默认禁止。

- 风险：通知权限差异导致行为不一致。  
  策略：按 API 分层处理并保留降级路径。

- 风险：语音识别设备差异导致稳定性问题。  
  策略：错误码分级处理 + 文本输入兜底。

- 风险：AI 生成代码风格不一致。  
  策略：固定代码模板、统一命名、合并前自动格式化与 lint。

---

## 7. 完成定义（Definition of Done）

满足以下条件视为 Phase 1 完成：

- 功能：快速输入、胶囊管理、提醒功能全部可用。
- 数据：全链路本地可持久化，无数据丢失。
- 同步：未实现任何真实同步链路，仅保留占位字段/接口。
- 质量：关键测试通过，性能指标达到阶段目标。
- 文档：每个 AUTO 场景均包含对应 OUT 验收描述。

---

## 8. 交付物清单

- 本文档：`AI代码生成计划-Phase1-无同步.md`
- 阶段实现记录（建议）：`Phase1-实现记录.md`
- 阶段测试报告（建议）：`Phase1-测试报告.md`
- 阶段审计报告：`AI代码生成计划-Phase1-无同步-审计报告.md`

