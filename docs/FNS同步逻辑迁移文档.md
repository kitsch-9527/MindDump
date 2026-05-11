# FNS 同步逻辑迁移文档

> 将旧项目 (`/code/MindDump`) 的 FNS 同步逻辑迁移到新项目 (`/code/anzhuo/MindDump`)

## 概览

### 决策清单

| # | 决策项 | 结论 |
|---|--------|------|
| 1 | 冲突检测（时间戳比较 + syncStatus 标记 CONFLICT） | ✅ 迁移 |
| 2 | 单文件胶囊支持 | ❌ 不迁移 |
| 3 | 逐 block 软删除 | ✅ 迁移 |
| 4 | tag → capsuleType 双向映射 + mergeOutboundJotTags | ✅ 迁移 |
| 5 | applyInboundAttachmentRemotePathsIfNeeded | ✅ 迁移 |
| 6 | capsuleAttachmentPathsForOutboundWikilinks + mimeTypeToOutboundExt | ✅ 迁移 |
| 7 | 推送端 tag 合并（mergeOutboundJotTags） | ✅ 迁移（#4 配套） |
| 8 | WebSocket 扩展拦截器（OkHttp 4.12.0 兼容性） | ✅ 保留 |

### 关键差异

旧项目类型为颜色名 (`RED`/`BLUE`/`GREEN`/`ORANGE`/`YELLOW`) → 新项目已改为语义名 (`IMPORTANT`/`FLASH`/`CHAT`/`TODO`/`INSPIRATION`)

---

## 迁移步骤

### Step 1: 冲突检测 + 逐 block 处理 (`CapsuleRepository.kt`)

#### 改动范围

**文件：** `core/src/main/java/com/minddump/core/data/CapsuleRepository.kt`

**当前函数：** `applyRemoteNoteModify` (L761-836) — 无冲突检测，远程始终覆盖

#### 替换逻辑

旧项目的 `applyJotFileModify` (旧文件 L538-728) 包含完整的逐 block 处理。关键行为：

```
收到远程 Jot blocks → 逐 block 处理：
  1. block.deleted ∧ 本地存在未删除:
     - block.updatedAt > localJotTs(row) → 标记 CONFLICT 或软删除
     - block.updatedAt <= localJotTs(row) → 忽略（本地更新）
  2. block.deleted ∧ 本地已删除 → 忽略
  3. block.deleted ∧ 本地不存在 → 忽略
  4. !block.deleted ∧ 本地已删除 → 恢复或标记 CONFLICT
  5. !block.deleted ∧ 本地不存在 → 创建新胶囊
  6. !block.deleted ∧ 本地存在 → 更新或标记 CONFLICT
```

**迁移后的 `applyRemoteNoteModify` 应：**

1. 接收远程内容 → `JotBlockCodec.parseJotBlocks()`
2. 读取本地日文件缓存
3. 逐 block 处理（复用旧项目 8 种场景分支）
4. 调用 `applyInboundAttachmentRemotePathsIfNeeded` 更新 media remotePath
5. 写回日文件缓存（使用 `replaceJotBlockById` / `removeJotBlockById`）

#### 关键函数修改

**`localJotTs(row)` 辅助函数：** 新项目 `FnsSyncOrchestrator.kt:1349` 已有 `mergeJotBlockIntoDayMarkdown()` — 拉取端的 timestamp 比较逻辑需引入。

旧项目的 timestamp 格式化：

```kotlin
private fun formatJotLocalDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
```

新项目已有类似 formatter (`jotTimestampFormatter`, L683)，可直接复用。

**注意：`parseMinddumpIdFromYamlFrontmatter` 不需要迁移**（单文件胶囊不迁移）。

---

### Step 2: 逐 block 软删除 (`CapsuleRepository.kt`)

#### 改动范围

**当前函数：** `applyRemoteNoteDelete` (L841-863) — 清空整个日文件缓存

**替换为：** 逐 block 软删除逻辑（旧项目 `applyJotFileModify` 中 block.deleted 分支，L571-601）

迁移后行为：

```
收到 NoteSyncDelete → 解析 blocks → 逐个处理：
  - 匹配的 block 且本地未删除 → 软删除（updatedAt + deletedAt）
  - 匹配的 block 且本地已删除 → 忽略
  - 不匹配的 block → 保留
→ 使用 removeJotBlockById 写回日文件缓存
```

**当前 `writeJotDayFileCache(dayKey, "")` (L862) 需改为** 只删除匹配 block 后的剩余内容。

---

### Step 3: tag → capsuleType 双向映射

#### 改动范围

**文件：** `core/src/main/java/com/minddump/core/data/CapsuleRepository.kt`

#### 3a. 映射表（新项目的类型是语义名称）

旧项目的颜色映射已废弃，需使用新项目的 `CapsuleType` enum：

```kotlin
private val CAPSULE_TYPE_BY_JOT_TAG: Map<String, String> =
    mapOf(
        CapsuleType.IMPORTANT.name to "闪念/重要",
        CapsuleType.TODO.name      to "闪念/待办",
        CapsuleType.INSPIRATION.name to "闪念/灵感",
        CapsuleType.CHAT.name      to "闪念/聊天",
        CapsuleType.FLASH.name     to "闪念/笔记",
    )

private val JOT_TAG_BY_CAPSULE_TYPE: Map<String, String> =
    CAPSULE_TYPE_BY_JOT_TAG.entries.associate { (k, v) -> v to k }
```

**注：`FLASH` 是默认兜底类型，`CapsuleType.FLASH.name == "FLASH"`**

#### 3b. `deriveInboundCapsuleTypeAndTagsJson`（拉取端）

复制旧项目 L1670-1678：

```kotlin
private fun deriveInboundCapsuleTypeAndTagsJson(
    jotTags: List<String>,
    fallbackCapsuleType: String,
): Pair<String, String?> {
    val normalized = JotBlockCodec.normalizeTags(jotTags)
    val typeTag = normalized.firstOrNull { CAPSULE_TYPE_BY_JOT_TAG.containsKey(it) }
    val capsuleType = typeTag?.let { CAPSULE_TYPE_BY_JOT_TAG[it] } ?: fallbackCapsuleType
    val storageTags = normalized.filter { it !in CAPSULE_TYPE_BY_JOT_TAG }
    return capsuleType to encodeJotTagsJson(storageTags)
}
```

**集成点：** 在 Step 1 中 block 新建和更新分支中调用。

#### 3c. `mergeOutboundJotTags`（推送端）

复制旧项目 L1664-1668：

```kotlin
private fun mergeOutboundJotTags(entityTagsJson: String?, capsuleType: String): List<String> {
    val typeTag = JOT_TAG_BY_CAPSULE_TYPE[capsuleType] ?: return decodeJotTagsJson(entityTagsJson)
    val base = decodeJotTagsJson(entityTagsJson).filter { it != typeTag }
    return JotBlockCodec.normalizeTags(listOf(typeTag) + base)
}
```

**集成点：** `buildJotBlockForOutbound` (L694-725) 中 `decodeTagsFromEntity` 调用处需改为先判断是否需要注入 capsuleType tag。如果 `useFixedTag` 启用，则 `mergeOutboundJotTags` 在 fixedTag 处理**之后**调用。

#### 3d. `encodeJotTagsJson` 辅助函数

旧项目 L1633:

```kotlin
private fun encodeJotTagsJson(tags: List<String>): String? =
    if (tags.isEmpty()) null else JSONArray(tags).toString()
```

#### 3e. `decodeJotTagsJson` 辅助函数

旧项目已有 `decodeTagsFromEntity` (新项目 L727-743)，功能相当。可以直接复用或重命名为 `decodeJotTagsJson`。

---

### Step 4: 附件 remotePath 管理

#### 改动范围

**文件：** `core/src/main/java/com/minddump/core/data/CapsuleRepository.kt`

#### 4a. `applyInboundAttachmentRemotePathsIfNeeded`（拉取端）

复制旧项目 L734-757：

```kotlin
private fun applyInboundAttachmentRemotePathsIfNeeded(
    capsuleId: String,
    attachments: List<String>,
    now: Long,
) {
    val rows = mediaItemDao.listByCapsuleIdSync(capsuleId)
    for ((sortIdx, attachPath) in attachments.withIndex()) {
        val normalized = attachPath.trim()
        if (normalized.isEmpty()) continue
        val row = rows.getOrNull(sortIdx) ?: continue
        mediaItemDao.updateRemotePath(row.id, normalized, now)
    }
}
```

**集成点：** Step 1 中每个 block 处理完成后调用。

#### 4b. `capsuleAttachmentPathsForOutboundWikilinks`（推送端）

复制旧项目 L1695-1713：

```kotlin
private fun capsuleAttachmentPathsForOutboundWikilinks(
    capsuleId: String,
    mediaDao: CapsuleMediaItemDao,
): Pair<List<String>, List<String>> {
    val paths = ArrayList<String>()
    val types = ArrayList<String>()
    for (row in mediaDao.listByCapsuleIdSync(capsuleId)) {
        val path = row.remotePath?.trim()?.takeIf { it.isNotEmpty() } ?: run {
            val ext = mimeTypeToOutboundExt(row.mimeType)
            val newPath = "MindDump/attachments/${UUID.randomUUID()}.$ext"
            mediaDao.updateRemotePath(row.id, newPath)
            newPath
        }
        paths.add(path)
        types.add(if (row.mimeType.startsWith("image/", ignoreCase = true)) "image" else "file")
    }
    return paths to types
}
```

**集成点：** `buildJotBlockForOutbound` (L694-725) 中 `attachments` 和 `attachmentTypes` 的构建逻辑。

#### 4c. `mimeTypeToOutboundExt`（推送端辅助）

复制旧项目 L1681-1692：

```kotlin
private fun mimeTypeToOutboundExt(mimeType: String): String {
    val sub = mimeType.substringAfter("/", "")
        .substringBefore(';').substringBefore('+').trim().lowercase()
    return when (sub) {
        "jpeg" -> "jpg"
        "" -> "bin"
        else -> sub.filter { it.isLetterOrDigit() }.ifBlank { "bin" }.take(16)
    }
}
```

---

### Step 5: WebSocket 扩展拦截器 (`RepositoryModule.kt`)

#### 改动范围

**文件：** `core/src/main/java/com/minddump/core/di/RepositoryModule.kt`

**当前 L57：**

```kotlin
fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder().build()
```

#### 修改为注入拦截器

**创建文件：** `core/src/main/java/com/minddump/core/sync/ws/FnsWebSocketSecExtensionsSanitizerInterceptor.kt`

内容直接复制旧项目的同名文件（`app/src/main/java/com/example/minddump/feature/sync/ws/FnsWebSocketSecExtensionsSanitizerInterceptor.kt`），包名改为 `com.minddump.core.sync.ws`。

**修改 `RepositoryModule.kt`：**

```kotlin
import com.minddump.core.sync.ws.FnsWebSocketSecExtensionsSanitizerInterceptor

@Provides @Singleton
fun provideOkHttpClient(): OkHttpClient =
    OkHttpClient.Builder()
        .addInterceptor(FnsWebSocketSecExtensionsSanitizerInterceptor)
        .build()
```

---

## 迁移依赖关系

```
Step 1 (冲突检测 + 逐 block 处理)
  ├── 依赖: JotBlockCodec.parseJotBlocks / replaceJotBlockById / removeJotBlockById（已有）
  ├── 依赖: localJotTs 时间戳比较（需添加）
  └── 集成: Step 3b (deriveInboundCapsuleTypeAndTagsJson)
  └── 集成: Step 4a (applyInboundAttachmentRemotePathsIfNeeded)

Step 2 (逐 block 软删除)
  ├── 依赖: JotBlockCodec.parseJotBlocks / removeJotBlockById（已有）
  └── 依赖: Step 1 的 block 处理分支

Step 3 (tag → capsuleType 映射)
  ├── 3b 依赖: JotBlockCodec.normalizeTags（已有）
  ├── 3c 集成: buildJotBlockForOutbound
  └── 3b 集成: Step 1 的 block 新建/更新分支

Step 4 (附件 remotePath)
  ├── 4a 依赖: CapsuleMediaItemDao.listByCapsuleIdSync / updateRemotePath（已有）
  ├── 4b 集成: buildJotBlockForOutbound
  └── 4c 依赖: 纯函数，无外部依赖

Step 5 (WebSocket 拦截器)
  └── 依赖: OkHttp 4.12.0（已有）
  └── 集成: RepositoryModule.provideOkHttpClient
```

---

## 文件改动汇总

| 文件 | 操作类型 | 说明 |
|------|----------|------|
| `core/.../data/CapsuleRepository.kt` | 修改 | `applyRemoteNoteModify` 整体替换 + 新增辅助函数 |
| `core/.../data/CapsuleRepository.kt` | 修改 | `applyRemoteNoteDelete` 替换为逐 block 删除 |
| `core/.../data/CapsuleRepository.kt` | 新增 | `deriveInboundCapsuleTypeAndTagsJson` |
| `core/.../data/CapsuleRepository.kt` | 新增 | `mergeOutboundJotTags` |
| `core/.../data/CapsuleRepository.kt` | 新增 | `applyInboundAttachmentRemotePathsIfNeeded` |
| `core/.../data/CapsuleRepository.kt` | 新增 | `capsuleAttachmentPathsForOutboundWikilinks` |
| `core/.../data/CapsuleRepository.kt` | 新增 | `mimeTypeToOutboundExt` |
| `core/.../data/CapsuleRepository.kt` | 新增 | `encodeJotTagsJson` |
| `core/.../data/CapsuleRepository.kt` | 新增 | 映射表 `JOT_TAG_BY_CAPSULE_TYPE` + `CAPSULE_TYPE_BY_JOT_TAG` |
| `core/.../sync/ws/FnsWebSocketSecExtensionsSanitizerInterceptor.kt` | 新建 | 从旧项目复制，改包名 |
| `core/.../di/RepositoryModule.kt` | 修改 | OkHttpClient 添加拦截器 |

---

## 验证要点

1. **冲突场景**：本地编辑未同步时收到远程更新 → 标记 CONFLICT，数据不丢失
2. **删除场景**：远程删除当天某个 block，其他 block 不受影响
3. **类型保留**：`#闪念/重要` tag → `IMPORTANT` 类型胶囊，双向往返一致
4. **附件路径**：推送时自动生成 remotePath，拉取时对齐 media 行
5. **WebSocket**：在代理/反向代理网络下连接正常
