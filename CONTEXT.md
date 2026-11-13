> [2026-11-13] 本文档为 6 月架构线历史资料，现行执行基线见 docs/设计/18-两阶段实施计划（多团队）.md 与 docs/设计/ 文档集。

# MindDump 领域概念

## 核心实体

- **Capsule（闪念胶囊）** — 最小笔记单位，包含内容、类型、媒体附件、待办项。通过 `FlashCapsuleEntity` 持久化。
- **CapsuleType** — 胶囊语义类型：FLASH（闪念/笔记）、IMPORTANT（闪念/重要）、TODO（闪念/待办）、CHAT（闪念/聊天）、INSPIRATION（闪念/灵感）
- **ContentMode** — 内容模式：NOTE（富文本/媒体）或 TODO（待办列表）

## 领域模块 (Data Layer)

- **CapsuleRepository** ✅ — 数据访问入口，管理 CRUD 事务、FNS 同步合并逻辑（`applyRemoteNoteModify`/`applyRemoteNoteDelete`）。合并自原 `CapsuleCrud`（已删除）。
- **CapsuleTodoManager** ✅ — 待办项生命周期管理（增删替换、完成切换、进度观察、TODO→NOTE 模式转换）。位于 `data/todo/CapsuleTodoManager.kt`。
- **CapsuleMediaManager** ✅ — 媒体附件生命周期（添加、删除、观察、远程路径分配、附件垃圾回收）。位于 `data/media/CapsuleMediaManager.kt`。
- **CapsuleSyncHelper** ✅ — FNS 同步状态管理（待推送查询、状态更新、乐观锁条件更新、远程删除队列）。位于 `data/sync/CapsuleSyncHelper.kt`。
- **JotBlockBuilder** ✅ — FNS JotBlock 构建/解析。位于 `data/jot/JotBlockBuilder.kt`。

## 同步 (Sync Layer)

- **FnsSyncOrchestrator** ✅ — 拆分自 1605 行单体为 5 个专注子模块：
  - **FnsConnectionManager** — WebSocket 连接生命周期 + 重连
  - **FnsPushProcessor** — 出站推送队列 + 重试
  - **FnsPullProcessor** — 入站 diff 拉取 + 冲突解决
  - **FnsAttachmentTransfer** — 分块上传/下载
  - **VaultPaths** ✅ — vault 附件路径操作纯函数集合（`normalizeRelative`、`toVaultPath`、`fromVaultPath`、`normalizeInboundJotPath`、`targetFile`、`attachmentMetaFromFile`）
- **JotBlock** — FNS 协议中的单条笔记块，包含 id、时间戳、内容、标签、附件路径。

## 同步状态

- **SyncStatus** — 同步状态机：LOCAL_ONLY → PENDING_PUSH → SYNCED / SYNC_FAILED / CONFLICT
- **MediaSyncState** — 媒体同步状态（注意：当前实现有 `deriveMediaSyncState` 逻辑错误，将"有本地文件"等同于"已同步"）

## 语音

- **VoiceCapture** ✅ — 语音录制接口（`core/voice/VoiceCapture.kt`），`SherpaOfflineVoiceCapture` 实现该接口。
  - 提供 `audioLevel`/`isRecording` StateFlow、`startRecording`/`startContinuousRecording`、`ensureEngineLoaded`
  - 被 `MindDumpWebBridge` 和 `FlashNoteSessionManager` 共用

## UI 模块 (app)

- **MindDumpWebBridge** ✅ — JavaScript 桥接，引入 Use-Case 层后缩减至 ~800 行：
  - **CapsuleUseCases** — CRUD + 类型映射 + 归档
  - **TodoUseCases** — 待办操作
  - **MediaUseCases** — 媒体管理 + 文件 I/O
  - **VoiceUseCases** — 语音录制 + 播放
  - **SettingsUseCases** — 设置读写
  - **PermissionUseCases** — 权限检查

## UI 模块 (service)

- **FlashNoteSessionManager** ✅ — 状态合并为单一 `FlashNoteUiState` sealed 类，替代之前 15 个独立 StateFlow
- **FlashNoteOverlayActivity** ✅ — 使用新版透明 ComponentActivity 覆盖层（旧版 CapsuleOverlayController 已删除）

## 外部系统

- **FNS（File Note System）** — 远程笔记同步协议。通过 WebSocket 双向同步 Capsule 与远程 Jot 文件。

## DI

- **RepositoryModule** — 提供所有数据层绑定（DAO、Managers、Cursor Stores、FnsSyncOrchestrator）
- **VoiceModule** — 提供 `VoiceCapture` 接口
- 所有 4 个 cursor store 和 6 个 use-case 类均有独立 `@Provides` 或 `@Inject` 绑定
