> [2026-11-13] 本文档为 6 月架构线历史资料，现行执行基线见 docs/设计/18-两阶段实施计划（多团队）.md 与 docs/设计/ 文档集。
> [2026-11-28] 现行技术架构/技术栈/扩展规则总入口见 docs/设计/26-技术架构与技术栈框架.md。
> [2026-11-28] 新增「智能侧边栏（v4）」词汇区：UI 侧边栏术语随 v4 重设计定案在此登记；6 月架构词汇仍具效，但 CapsuleType 一节已过时（现行 = RED/ORANGE/YELLOW/GREEN/BLUE 五色语义，见 docs/设计/03 号与 app/src/web/src/lib/typeLabels.ts）。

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
- **JotBlockBuilder** ✅ — FNS JotBlock 构建/解析。位于 `data/jot/JotBlockBuilder.kt`。（2026-11-29 核对：已随迁移从主干删除，附件同步待 FNS 模块回归，见 27 号 §2/D2）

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
- **波形 sidecar（peaks.json）** ✅ — 录音 WAV 的 96 桶峰值派生缓存（`<同名>.peaks.json`，`core/voice/WaveformPeaks.kt`）：PCM→WAV 转换循环内零成本顺带产出，legacy WAV 经 `getVoiceWaveform` RPC 懒算补写；纯派生（可随时由 WAV 重建），不进库、不参与同步，孤儿清理随 `cleanupOrphanWav` 连带删除。
- **录音波形条（VoiceWaveStrip）** ✅ — 编辑页滚动流最末的单行组件（`app/src/web/src/components/VoiceWaveStrip.svelte`）：点按播放 / 横拖 seek / 长按交系统应用打开（FileProvider + ACTION_VIEW chooser）。播放走全局单实例 `VoicePlaybackController`，进度经 `voicePlayback` 事件按 capsuleId 归属。设计稿：`docs/设计/ui/编辑页录音波形条-生成逻辑与交互设计.html`（§8 实施记录）。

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

## 智能侧边栏（v4 定案词汇，2026-11-28 起）

- **把手（Edge Handle）** — 屏幕右缘的纯触发入口：固定灰白条，与内容无关；触发后面板出现。样式不在 v4 重设计范围内。
- **面板（Panel）** — 把手触发后出现的浮层（v4 定案：无卡片背景，功能条/品牌行/药丸以胶囊形态直接浮于宿主 app 上，透明捕获层承载点击空白关闭）。内容按三区块组织：置顶功能胶囊 → 品牌快捷入口 → 胶囊内容显示。
- **置顶功能胶囊（功能条）** — 面板顶部一条深色玻璃工具胶囊；五钮定案：写一条（+）、剪贴板、截图（✂，2026-11-29 修订取代 ⌃⌄：一键截屏落新随手记，截图时侧边栏完全隐藏）、设置（⚙，2026-11-29 修订取代「保存」：关面板跳 App 设置页 #/settings）、按住说话。
- **品牌快捷入口（品牌行）** — 微信/支付宝的扫一扫与付款码四个动作，以小图标行形态呈现；动作为外部白名单跳转。
- **待办药丸** — 胶囊内容显示中代表待办行的实色药丸；左侧圆圈○勾选框；勾掉闭环（落库即真/划线/撤销）语义承自 v3。
- **最近药丸** — 胶囊内容显示中代表最近胶囊的实色药丸；左侧小圆点（非勾选语义）；仅速览。
- **胶囊内容显示** — 面板第三区块：待办区（上）+ 最近区（下）两个子区；中转站/回收站入口收纳在最近区头。
- **勾掉闭环** — 勾选待办 → 落库即真 → 划线 → 撤销窗 → 离场的完整语义链（v3 W1–W5；25 号修订：勾选 = 改写正文任务行标记，待办行在同一事务内同步）。
- **快速输入泡** — 免启动 App 的透明打字录入宿主；2026-11-29 起仅由剪贴板 W6 降级链路唤起（原功能条「保存」钮已改为 ⚙ 设置，Q2/Q3 修订）。
- **原位展开卡** — 点药丸后在其位置展开的全文卡片：待办卡含进度与打开/播放/收起；最近卡含日期头与打开/复制全文/删除。
- **功能条态** — 面板的收缩形态（2026-11-29 修订：面板开启时再点把手触发，原 ⌃⌄ 钮移除让位截图钮）：仅剩置顶功能胶囊悬浮、垂直对齐把手，再点把手恢复展开态。
- **截图确认卡** — 工具条 ✂ 截屏后在最近区顶部出现的原位展开卡变体：无正文区，日期头 + 图片chip + 附件行（缩略图 + 图注输入）+ 打开/删除；确认/忽略后收为药丸落位（Q20）。
- **图注** — 挂在截图附件上的单行说明（`capsule_media_items.extensions` JSON 的 caption 键，≤50 字）：不烧进图片、不改正文、随附件删；卡内附件行与图片查看层均可补写/改写（Q19）。
- **胶囊图片标** — 带图片附件的单行药丸右缘（时间片左侧）的图片 glyph（≥2 张带 ×n）；被动状态标，多待办胶囊收起行不加（Q21）。

## 待办数据模型（25 号定案词汇，2026-11-28 起）

- **任务行** — 正文里匹配 `- [ ]` / `- [x]` 语法的一行（含嵌套）；待办的**唯一真相**。空文本的任务行不算待办、不占序号。
- **投影** — `capsule_todo_items` 是正文任务行的确定性投影：行没有独立生命周期，随时可由正文重建。只有 ORANGE 胶囊有投影（X9）。
- **单一写入口** — 待办只能经两类写入变更：**正文变换**（改一处，事务内对最新正文求值）与**带基线保存**（整篇覆盖，基线不符即拒绝）。除投影同步外，任何代码不得写 `capsule_todo_items`。
- **保存基线** — 客户端上次与原生同步的正文原文；把「别处改过」变成显式冲突而不是静默覆盖。
