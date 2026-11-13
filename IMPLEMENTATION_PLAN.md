> [2026-11-13] 本文档为 6 月架构线历史资料，现行执行基线见 docs/设计/18-两阶段实施计划（多团队）.md 与 docs/设计/ 文档集。

# MindDump 实施计划

> KISS + Unix 哲学：每个阶段做一件事，做好。不提前抽象。

## 总览

| 阶段 | 名称 | 前置 | 产出物 | 预估上下文数 |
|------|------|------|--------|------------|
| 1 | 数据模型与数据库层 | 无 | Entity, DAO, Database, Domain, DataStore | 2~3 |
| 2 | 卡片 CRUD 基础操作 | Phase 1 | CapsuleRepository CRUD, WebBridge | 2~3 |
| 3 | 媒体附件与待办项 | Phase 1~2 | Media lifecycle, Todo operations | 2~3 |
| 4 | 配置页完整实现 | Phase 1 | Settings UI, FNS subpage, permission bridge | 2~3 |
| 5 | 音量键快速捕获 | Phase 2, 4 | AccessibilityService, OverlayActivity | 2~3 |
| 6 | 回收站 | Phase 2 | Trash UI, restore, hard delete | 1~2 |
| 7 | FNS 同步集成 | Phase 1~3 | Sync orchestrator, conflict, WebSocket | 3~4 |
| 8 | Obsidian 卡片对齐 | Phase 7 | Plugin card display | 1~2 |
| 9 | 语音输入 | Phase 3, 5 | Sherpa-ONNX voice | 2~3 |

## Phase 1: 数据模型与数据库层

**输入**: `docs/01-数据模型与数据库层.md`
**依赖**: 无（基础层）
**目标**: 创建所有 Room Entity、DAO、Database 和 Domain 模型；TriggerSettings 迁移到 DataStore

### 子任务
1. 创建 5 个 Entity 类（FlashCapsuleEntity, TodoItemEntity, CapsuleMediaItemEntity, ReminderEntity, PendingRemoteDeletionEntity）+ 删除 TriggerSettingsEntity
2. 创建 5 个 DAO 接口（FlashCapsuleDao, TodoItemDao, CapsuleMediaItemDao, ReminderDao, PendingRemoteDeletionDao）
3. 创建 AppDatabase（版本 2，fallbackToDestructiveMigration）
4. 创建 Domain 模型 data class + 枚举常量（CapsuleType, SyncStatusValues, ContentModeValues, InputMethodValues）
5. 创建 DataStore Preferences 实现替换 Room TriggerSettingsDao
6. 更新 DI 模块（DatabaseModule, SettingsModule）
7. 删除旧 Room TriggerSettings 相关文件

### 输出制品
- `core/.../data/local/entity/*Entity.kt`
- `core/.../data/local/dao/*Dao.kt`
- `core/.../data/local/MindDumpDatabase.kt`
- `core/.../domain/*.kt`
- `core/.../settings/TriggerSettingsStore.kt`
- `core/.../di/*Module.kt`

### 提交信息
```
jj commit -m "feat(phase1): 数据模型与数据库层 — 5个Entity + DAO + DataStore 设置存储"
```

---

## Phase 2: 卡片 CRUD 基础操作

**输入**: `docs/02-卡片CRUD基础操作.md`
**依赖**: Phase 1
**目标**: 实现 CapsuleRepository 核心 CRUD + WebBridge 桥接

### 子任务
1. 实现 CapsuleRepository（insertNew, insertTodoCapsule, upsertDraft, getById, observeActiveDesc, observeDeletedDesc, updateExisting, softDeleteById, deleteHardById, togglePinned, toggleFavorite）
2. 实现 MindDumpWebBridge 桥接方法（saveCapsule, getCapsule, listActiveCapsules）
3. 实现 capsuleType 双向映射（Web 颜色名 ↔ Core 语义名）

### 提交信息
```
jj commit -m "feat(phase2): 卡片 CRUD 基础操作 — CapsuleRepository + WebBridge"
```

---

## Phase 3: 媒体附件与待办项

**输入**: `docs/03-媒体附件与待办项.md`
**依赖**: Phase 1~2
**目标**: 媒体附件生命周期 + TodoItem 操作

### 子任务
1. 媒体附件：文件复制、observe、removeMediaItem（引用计数）
2. 待办项：replaceTodoItems、toggleTodoItemDone、observeTodoProgress、convertTodoCapsuleToNote
3. WebBridge：addMedia、removeMedia、replaceTodoItems、toggleTodoDone

### 提交信息
```
jj commit -m "feat(phase3): 媒体附件与待办项 — 媒体生命周期 + Todo 操作"
```

---

## Phase 4: 配置页完整实现

**输入**: `docs/04-配置页完整实现.md`
**依赖**: Phase 1
**目标**: Settings.svelte 完整 UI + FNS 二级页面 + 权限桥接

### 子任务
1. WebBridge 6 个权限检查/跳转方法
2. Settings.svelte 补充：权限管理、触发键 Select、自动录音延迟、图片管理、条件灰显
3. 验证 SyncSettings.svelte 完整性

### 提交信息
```
jj commit -m "feat(phase4): 配置页完整实现 — Settings UI + 权限桥接 + FNS 子页面"
```

---

## Phase 5: 音量键快速捕获

**输入**: `docs/05-音量键快速捕获.md`
**依赖**: Phase 2, 4
**目标**: 长按音量键触发半透明悬浮覆盖层

### 子任务
1. VolumeKeyAccessibilityService（onKeyEvent + 长按计时器）
2. VolumeKeyTriggerManager（计时器、事件回放、音量保持）
3. FlashNoteOverlayActivity（悬浮 Activity + WebView UI）
4. TriggerRouter（Intent extras 构建 + 启动）

### 提交信息
```
jj commit -m "feat(phase5): 音量键快速捕获 — AccessibilityService + OverlayActivity"
```

---

## Phase 6: 回收站

**输入**: `docs/06-回收站.md`
**依赖**: Phase 2
**目标**: 回收站 UI + 恢复 + 永久删除

### 子任务
1. Repository 方法：restoreById, deleteHardAllArchived, purgeSoftDeletedOlderThan
2. WebBridge：restoreCapsule, deleteHardCapsule, deleteHardAllArchived, listDeletedCapsules
3. 回收站 UI（#/trash 路由、胶囊列表、恢复/删除按钮、清空按钮）

### 提交信息
```
jj commit -m "feat(phase6): 回收站 — 恢复 + 永久删除 + UI"
```

---

## Phase 7: FNS 同步集成

**输入**: `docs/07-FNS同步集成.md`
**依赖**: Phase 1~3
**目标**: WebSocket 笔记同步 + 文件同步

### 子任务
1. 冲突检测（逐 block 时间戳比较）
2. 逐 block 软删除
3. tag ↔ capsuleType 双向映射
4. 附件 remotePath 管理
5. WebSocket 扩展拦截器
6. 文件同步（二进制帧传输）

### 提交信息
```
jj commit -m "feat(phase7): FNS 同步集成 — 冲突检测 + WebSocket + 文件同步"
```

---

## Phase 8: Obsidian 卡片对齐

**输入**: `docs/08-Obsidian卡片对齐.md`
**依赖**: Phase 7
**目标**: Obsidian 插件卡片显示与 Android 端对齐

### 子任务
1. types.ts：新增 capsuleType 字段 + 颜色映射
2. utils.ts：deriveCapsuleType 解析
3. view.ts：卡片渲染改造（meta 行、左侧色条、限高遮罩、FAB）
4. styles.css：新增卡片样式

### 提交信息
```
jj commit -m "feat(phase8): Obsidian 卡片对齐 — 类型色条 + 限高 + FAB"
```

---

## Phase 9: 语音输入

**输入**: `docs/09-语音输入.md`
**依赖**: Phase 3, 5
**目标**: Sherpa-ONNX 离线语音识别

### 子任务
1. SherpaOnnxModelInstaller（模型下载/解压/降级）
2. SherpaOfflineVoiceCapture（PCM 录音 + ONNX 推理）
3. 波形处理（电平计算 + 波形解码）
4. 语音文件管理（voiceRecordingPath）
5. WebBridge（startVoiceCapture, stopVoiceCapture, playVoiceRecording）
6. 覆盖层集成（语音按钮 + 电平条）

### 提交信息
```
jj commit -m "feat(phase9): 语音输入 — Sherpa-ONNX 离线语音 + 波形 + 文件管理"
```

---

## Review 规则

每个阶段完成后触发 Review：
- 输入：`jj diff` 出该阶段所有变更
- 检查项：与需求文档一致、KISS（不做过度设计）、编译通过
- 结果：通过 → `jj commit` → 下一阶段；打回 → 修复 Agent 修正 → 再 Review

## 交付物

全部阶段完成 + Review 通过后生成：
- `DELIVERY.md`：变更摘要 + 架构决策 + 未完成项
