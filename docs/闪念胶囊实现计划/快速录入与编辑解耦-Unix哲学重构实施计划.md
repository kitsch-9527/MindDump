# 快速录入与编辑解耦（Unix 哲学）实施计划

## 1. 目标与验收口径

### 1.1 目标

- 将“快速录入”与“编辑”拆分为两个独立组件与路由，不再共用同一页面状态机。
- 采用 Unix 哲学重构：单一职责、小接口、可组合、可替换。
- 降低 `flashnote` 现有混合逻辑复杂度，逐步沉淀为 `capture` / `editor` / `sharednote` 三层能力。

### 1.2 核心验收点

- 快速录入路径仅负责输入与提交，不承载复杂编辑操作。
- 编辑路径仅负责读取/修改/发布，不关心触发来源（音量键、首页按钮、悬浮入口）。
- Overlay、主界面、触发服务在“保存成功/失败语义”上行为一致。
- 迁移完成后，`FlashNoteScreen` 不再作为混合入口，保留兼容期后可删除。

---

## 2. 改造范围与边界

- 本次改造涉及：
  - 导航路由分离（`capture` 与 `edit`）
  - `feature/flashnote` 职责拆分
  - 新增 `feature/capture`、`feature/editor`、`feature/sharednote`
  - Overlay 与主导航入口统一
- 本次不涉及：
  - Room schema 变更（无新增表）
  - 提醒调度策略重做
  - 语音识别引擎实现替换（仅调整调用边界）

---

## 3. 方案定义（Unix 哲学落地）

- **单一职责**：每个组件只处理一类能力（录入、编辑、校验、映射、发布）。
- **窄接口通信**：上层仅依赖 use case 与 gateway，不直接拼装 Repository 细节。
- **组合式 UI**：`Screen` 只编排子组件，不承载跨域业务分支。
- **薄入口层**：`Activity` / `NavHost` 只做路由和参数转发，不做业务决策。
- **可替换实现**：输入来源（文本/语音/悬浮）统一映射到 `CaptureCommand`。

---

## 4. 按文件粒度改动清单

## 4.1 新增文件（Add）

### A. Capture（快速录入）

- `app/src/main/java/com/example/minddump/feature/capture/domain/CaptureCommand.kt`
  - 定义快速录入输入模型（`source`、`text`、`voice`、`color`、`traceId`）。
- `app/src/main/java/com/example/minddump/feature/capture/domain/CaptureResult.kt`
  - 定义提交结果与错误语义。
- `app/src/main/java/com/example/minddump/feature/capture/domain/SubmitCaptureUseCase.kt`
  - 统一快速保存流程。
- `app/src/main/java/com/example/minddump/feature/capture/domain/CaptureErrorMapper.kt`
  - 统一错误映射。
- `app/src/main/java/com/example/minddump/feature/capture/ui/QuickCaptureInputBar.kt`
  - 文本输入区组件。
- `app/src/main/java/com/example/minddump/feature/capture/ui/QuickCaptureVoiceRow.kt`
  - 语音输入状态组件。

### B. Editor（编辑）

- `app/src/main/java/com/example/minddump/feature/editor/domain/EditorDraft.kt`
  - 编辑态模型。
- `app/src/main/java/com/example/minddump/feature/editor/domain/LoadDraftUseCase.kt`
  - 加载已有草稿。
- `app/src/main/java/com/example/minddump/feature/editor/domain/UpdateDraftUseCase.kt`
  - 编辑过程更新。
- `app/src/main/java/com/example/minddump/feature/editor/domain/PublishDraftUseCase.kt`
  - 提交发布。
- `app/src/main/java/com/example/minddump/feature/editor/ui/EditorScreen.kt`
  - 应用内编辑与新建会话入口（`capture/*`、`editor/*` 均经此进入 `FlashNoteInAppEditorScaffold`；不再保留与之前 `QuickCaptureScreen` 等价的重复壳文件）。
- `app/src/main/java/com/example/minddump/feature/editor/ui/EditorToolbar.kt`
  - 编辑工具栏。
- `app/src/main/java/com/example/minddump/feature/editor/ui/EditorTodoSection.kt`
  - Todo 区块。
- `app/src/main/java/com/example/minddump/feature/editor/ui/EditorMediaSection.kt`
  - 媒体区块。
- `app/src/main/java/com/example/minddump/feature/editor/ui/EditorMarkdownSection.kt`
  - Markdown 区块。

### C. Shared Note（共享域能力）

- `app/src/main/java/com/example/minddump/feature/sharednote/domain/NoteValidator.kt`
  - 内容校验规则。
- `app/src/main/java/com/example/minddump/feature/sharednote/domain/NoteMapper.kt`
  - 领域模型映射。
- `app/src/main/java/com/example/minddump/feature/sharednote/data/CapsuleNoteGateway.kt`
  - 面向 use case 的仓储适配层。

### D. 路由

- `app/src/main/java/com/example/minddump/app/navigation/CaptureRoute.kt`
  - 快速录入路由定义与参数构造。
- `app/src/main/java/com/example/minddump/app/navigation/EditorRoute.kt`
  - 编辑路由定义与参数构造。

## 4.2 修改文件（Modify）

### A. 路由与导航

- `app/src/main/java/com/example/minddump/app/navigation/AppNavHost.kt`
  - 增加 `capture` 与 `edit` 两条主路由，并维护旧路由兼容跳转。
- `app/src/main/java/com/example/minddump/app/navigation/TriggerEntry.kt`
  - 统一触发源到 `CaptureRoute` 参数映射。

### B. Overlay / Activity

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteOverlayActivity.kt`
  - 调整为仅承载快速录入入口，不再直接装配混合编辑页面。
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashCapsulePrototypeOverlayActivity.kt`
  - 与新入口协议对齐，统一参数校验与日志口径。

### C. 现有混合逻辑迁移

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt`
  - 提交/发布逻辑迁移到 use case，ViewModel 保留状态编排职责。
- `app/src/main/java/com/example/minddump/feature/flashnote/domain/QuickCaptureBackend.kt`
  - 过渡期适配，逐步弱化分支职责。
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
  - 布局体演变为 `CapsuleNoteEditorLayout`；`AppNavHost` 内 `FlashNoteEditorRoute` 统一装配 `EditorScreen`。

### D. 复用组件迁移

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/MarkdownWysiwygEditor.kt`
  - 复用到 `EditorMarkdownSection`。
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashTodoChecklistSection.kt`
  - 能力迁移到 `EditorTodoSection`。
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashMediaEditorItem.kt`
  - 能力迁移到 `EditorMediaSection`。
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleQuickInputUi.kt`
  - 迁移到 `feature/capture/ui`。

### E. DI 与文档

- `app/src/main/java/com/example/minddump/di/AppModule.kt`
  - 注册新 use case / gateway 依赖。
- `app/src/main/java/com/example/minddump/di/RepositoryModule.kt`
  - 补充 gateway provider（如需要）。
- `docs/代码结构.md`
  - 更新顶层目录、功能域说明、导航说明。

## 4.3 删除文件（Delete，Phase 3/4 执行）

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`（新屏完全替代后）
- `app/src/main/java/com/example/minddump/feature/flashnote/domain/QuickCaptureBackend.kt`（use case/gateway 完成替代后）
- 其它仅服务旧混合页面的过渡状态类（以引用图与编译结果为准）

---

## 5. 分阶段执行计划（含提交粒度）

### Phase 0：边界冻结（1 天）

- 补充行为基线测试：快速保存、编辑回填、空内容失败。
- 输出迁移 check-list，冻结路由与术语口径（capture/edit）。

### Phase 1：先抽领域（2~3 天）

- 新增 `capture/editor/sharednote` domain 与 gateway。
- `FlashNoteViewModel` 改为调用 use case，但 UI 行为保持不变。
- **建议提交**：`refactor(domain): extract capture/editor usecases`

### Phase 2：拆 UI（2~4 天）

- 引入 `EditorScreen` 与子组件；应用内新建与编辑共用 `FlashNoteInAppEditorScaffold` / `CapsuleNoteEditorLayout`。
- `FlashNoteScreen` 以布局体（`CapsuleNoteEditorLayout`）形式被 scaffold / Overlay 装配，不再作为 Nav 混合入口。
- **建议提交**：`refactor(ui): split quick capture and editor screens`

### Phase 3：入口收敛（1~2 天）

- Overlay 与 `AppNavHost` 对齐新路由。
- 旧混合路由改为兼容跳转并埋点观察。
- **建议提交**：`refactor(nav): unify overlay and app entry routes`

### Phase 4：清理与收口（1 天）

- 删除废弃文件与分支。
- 更新 `docs/代码结构.md` 与实现文档。
- **建议提交**：`chore(cleanup): remove legacy flashnote mixed flow`

---

## 6. 测试与回归计划

### 6.1 单元测试

- `SubmitCaptureUseCaseTest`
- `PublishDraftUseCaseTest`
- `NoteValidatorTest`

### 6.2 集成测试

- `AppNavHost` 路由：`capture` / `edit` / 兼容旧路由跳转。
- Overlay 启动后快速保存与退出链路。

### 6.3 手工回归矩阵

- 触发来源：首页按钮、音量键触发、悬浮入口。
- 内容类型：纯文本、todo、媒体、提醒、语音结果。
- 生命周期：冷启动、热启动、后台恢复、旋转重建。

---

## 7. 风险与应对

- **风险：迁移期双路由并存导致状态不一致**
  - 应对：统一通过 use case 落库，旧路由只做参数桥接。
- **风险：ViewModel 拆分后事件分发复杂**
  - 应对：引入明确的 `Intent/Event` 协议与单向数据流。
- **风险：Overlay 与主页面行为偏差**
  - 应对：共享 `SubmitCaptureUseCase`，并做同场景回归对照。
- **风险：清理阶段误删仍被引用代码**
  - 应对：分阶段删除，删除前执行全量编译与引用检查。

---

## 8. 交付物

- 本实施计划文档（当前文件）。
- 分阶段代码提交（建议 4 个提交，便于回滚）。
- 回归测试记录（单元 + 集成 + 手工矩阵）。
- `docs/代码结构.md` 更新稿（目录与路由说明同步）。
