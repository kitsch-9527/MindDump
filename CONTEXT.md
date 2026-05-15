# MindDump 领域概念

## 核心实体

- **Capsule（闪念胶囊）** — 最小笔记单位，包含内容、类型、媒体附件、待办项。通过 `FlashCapsuleEntity` 持久化。
- **CapsuleType** — 胶囊语义类型：FLASH（闪念/笔记）、IMPORTANT（闪念/重要）、TODO（闪念/待办）、CHAT（闪念/聊天）、INSPIRATION（闪念/灵感）
- **ContentMode** — 内容模式：NOTE（富文本/媒体）或 TODO（待办列表）

## 领域模块

- **CapsuleCrud** — 胶囊基本 CRUD（创建、更新、软/硬删除、恢复、置顶/收藏切换、观察流）。尚未提取，位于 CapsuleRepository（~180 行）。
- **CapsuleTodoManager** ✅ — 待办项生命周期管理（增删替换、完成切换、进度观察、TODO→NOTE 模式转换）。位于 `data/todo/CapsuleTodoManager.kt`。
- **CapsuleMediaManager** ✅ — 媒体附件生命周期（添加、删除、观察、远程路径分配、附件垃圾回收）。位于 `data/media/CapsuleMediaManager.kt`。
- **CapsuleSyncHelper** ✅ — FNS 同步状态管理（待推送查询、状态更新、乐观锁条件更新、远程删除队列）。位于 `data/sync/CapsuleSyncHelper.kt`。
- **JotBlockBuilder** ✅ — FNS JotBlock 构建/解析、Day 文件缓存 I/O、远程修改/删除/重命名应用、tag→CapsuleType 映射。位于 `data/jot/JotBlockBuilder.kt`。

## 外部系统

- **FNS（File Note System）** — 远程笔记同步协议。通过 WebSocket 双向同步 Capsule 与远程 Jot 文件。
- **JotBlock** — FNS 协议中的单条笔记块，包含 id、时间戳、内容、标签、附件路径。
- **Sherpa ONNX** — 离线语音识别引擎，作为预编译 AAR 集成。

## 同步

- **SyncStatus** — 同步状态机：LOCAL_ONLY → PENDING_PUSH → SYNCED / SYNC_FAILED / CONFLICT
- **MediaSyncState** — 媒体同步状态（注意：当前实现有 `deriveMediaSyncState` 逻辑错误，将"有本地文件"等同于"已同步"）
