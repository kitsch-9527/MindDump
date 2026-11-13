# Step 7: FNS 同步集成

> **概要**: 将旧项目的 FNS 同步逻辑迁移到新项目，完成 WebSocket 笔记同步 + 文件同步
> **前置依赖**: Steps 1–3（数据层 + CRUD + 附件已就绪）
> **涉及文件**: `CapsuleRepository.kt`, `FnsSyncOrchestrator.kt`, `RepositoryModule.kt`, `ws/FnsWebSocketSecExtensionsSanitizerInterceptor.kt`

---

## 1. 规格说明

### 1.1 迁移决策清单

| # | 决策项 | 结论 |
|---|--------|------|
| 1 | 冲突检测（时间戳比较 + syncStatus=CONFLICT） | ✅ 迁移 |
| 2 | 单文件胶囊支持 | ❌ 不迁移 |
| 3 | 逐 block 软删除 | ✅ 迁移 |
| 4 | tag → capsuleType 双向映射 + mergeOutboundJotTags | ✅ 迁移 |
| 5 | applyInboundAttachmentRemotePathsIfNeeded | ✅ 迁移 |
| 6 | capsuleAttachmentPathsForOutboundWikilinks + mimeTypeToOutboundExt | ✅ 迁移 |
| 7 | 推送端 tag 合并（mergeOutboundJotTags） | ✅ 迁移（#4 配套） |
| 8 | WebSocket 扩展拦截器（OkHttp 4.12.0 兼容性） | ✅ 保留 |

### 1.2 同步流程

```
WS 连接建立 → Authorization → ClientInfo → NoteSync/FileSync
  → 双向帧交互（NoteSyncModify / NoteModify / FileUpload…）
  → NoteSyncEnd + FileSyncEnd
  → 连接保持（心跳）
```

**光标同步**: `FnsNoteSyncCursorStore` / `FnsFileSyncCursorStore` — DataStore key `last_time_ms`

**Hash**: `fnsHash32(input)` — hash*31 + codeUnit 算法，输出有符号 32 位整数字符串

### 1.3 capsuleType ↔ Jot tag 映射

| CapsuleType | Jot tag |
|------------|---------|
| FLASH | 闪念/笔记 |
| IMPORTANT | 闪念/重要 |
| TODO | 闪念/待办 |
| CHAT | 闪念/聊天 |
| INSPIRATION | 闪念/灵感 |

---

## 2. 实施步骤

### Step 7.1: 冲突检测 + 逐 block 处理

**目标**: 替换 `applyRemoteNoteModify`（L761-836）— 从"远程始终覆盖"改为逐 block 冲突检测

**逻辑**:
```
收到远程 Jot blocks → 逐 block 处理:
  1. block.deleted ∧ 本地未删除 → 标记 CONFLICT 或软删除
  2. block.deleted ∧ 本地已删除 → 忽略
  3. block.deleted ∧ 本地不存在 → 忽略
  4. !block.deleted ∧ 本地已删除 → 恢复或标记 CONFLICT
  5. !block.deleted ∧ 本地不存在 → 创建新胶囊
  6. !block.deleted ∧ 本地存在 → 更新或标记 CONFLICT
```

**关键函数**: `localJotTs(row)` 辅助函数 — 时间戳比较（`yyyy-MM-dd HH:mm:ss` 格式）

### Step 7.2: 逐 block 软删除

**目标**: 替换 `applyRemoteNoteDelete`（L841-863）— 从"清空整个日文件"改为逐 block 软删除

行为:
- 接收 `NoteSyncDelete` → 解析 blocks → 逐个处理
- 匹配的 block 且本地未删除 → 软删除（updatedAt + deletedAt）
- 匹配的 block 且本地已删除 → 忽略
- 不匹配的 block → 保留

### Step 7.3: tag → capsuleType 双向映射

**新增函数**:
- `deriveInboundCapsuleTypeAndTagsJson(jotTags, fallbackCapsuleType)` — 拉取端：从 tags 提取 capsuleType
- `mergeOutboundJotTags(entityTagsJson, capsuleType)` — 推送端：将 capsuleType 编码为 tag
- `encodeJotTagsJson(tags)` / `decodeJotTagsJson(tagsJson)` — JSON 序列化辅助

**集成点**:
- `deriveInboundCapsuleTypeAndTagsJson` → Step 7.1 的 block 新建/更新分支中调用
- `mergeOutboundJotTags` → `buildJotBlockForOutbound` 中 `decodeTagsFromEntity` 调用处

### Step 7.4: 附件 remotePath 管理

**新增函数**:
- `applyInboundAttachmentRemotePathsIfNeeded(capsuleId, attachments, now)` — 拉取端：对齐 media 行的 remotePath
- `capsuleAttachmentPathsForOutboundWikilinks(capsuleId, mediaDao)` — 推送端：生成附件路径列表
- `mimeTypeToOutboundExt(mimeType)` — 辅助：MIME → 扩展名

**集成点**:
- `applyInboundAttachmentRemotePathsIfNeeded` → Step 7.1 各 block 处理完成后调用
- `capsuleAttachmentPathsForOutboundWikilinks` → `buildJotBlockForOutbound`

### Step 7.5: WebSocket 扩展拦截器

**创建**: `core/.../sync/ws/FnsWebSocketSecExtensionsSanitizerInterceptor.kt`
从旧项目复制同名文件，包名改为 `com.minddump.core.sync.ws`。

**修改**: `RepositoryModule.kt` 中 OkHttpClient 添加该拦截器。

### Step 7.6: 文件同步（二进制帧传输）

**二进制帧格式**: 42 字节头部 + 可变负载

```
Offset  Size  Content
0       2     "00" (ASCII)
2       36    会话 ID (UUID UTF-8, \0 填充至 36 字节)
38      4     块索引 (int32, 大端序; -1 标记最后一帧)
42      N     块数据
```

**上传流程**: NoteModify 推送后 → 逐文件 `FileUploadCheck` → 服务器 `FileUpload{sessionId}` → 分块上传 → `FileUploadAck`
**下载流程**: `FileSyncUpdate` → `FileChunkDownload` → 接收二进制帧 → 写入本地 attachments/

---

## 3. 验证清单

| # | 检查项 | 方法 |
|---|--------|------|
| 1 | 本地编辑未同步时收到远程更新 → 标记 CONFLICT，数据不丢失 | 集成测试 |
| 2 | 远程删除某个 block，其他 block 不受影响 | 集成测试 |
| 3 | `#闪念/重要` tag → IMPORTANT 类型胶囊 | 集成测试 |
| 4 | IMPORTANT → tag→#闪念/重要 推送，双向往返一致 | 单元测试 |
| 5 | 推送时附件 remotePath 自动生成，拉取时对齐 media 行 | 集成测试 |
| 6 | 文件分块传输完整正确（编码/解码对称） | 单元测试 |
| 7 | WebSocket 在代理/反向代理网络下连接正常 | 集成测试 |
| 8 | 光标持久化：每次 SyncEnd 后 DataStore 正确更新 | 单元测试 |
