# Step 2: 卡片 CRUD 基础操作

> **概要**: 实现 CapsuleRepository 核心 CRUD 方法，完成卡片的创建/读取/更新/删除
> **前置依赖**: Step 1（数据模型已就绪）
> **涉及文件**: `core/.../data/CapsuleRepository.kt`, Web Bridge 接口

---

## 1. 规格说明

### 1.1 创建方法

**`insertNew(content, capsuleType, inputMethod, source): Result<String>`** — NOTE 模式

| 参数 | 约束 |
|------|------|
| content | trim() 后非空，不合路径 |
| capsuleType | CapsuleType.isValid() == true |
| inputMethod | voice/manual/mixed |
| source | 任意非空触发源标识 |

行为：生成 UUID id → createdAt/updatedAt=now → deletedAt=null → syncStatus=LOCAL_ONLY → contentMode="NOTE"

**`insertTodoCapsule(content, capsuleType, inputMethod, source): Result<String>`** — TODO 模式

- content 按换行分割，每行作为一条 TodoItem
- 剔除空行
- 含 `![](...)` / `![[` 引用的行 → IllegalStateException
- contentMode="TODO"

**`insertTodoCapsule(lines: List<TodoLineDraft>, ...)`** — 预解析行模式

**`upsertDraft(id?, content, capsuleType, inputMethod, source): Result<String?>`** — 草稿模式

- id=null → 创建新卡片
- id!=null → 更新已有
- 空内容 → 不创建/不更新，成功返回 id

### 1.2 读取

| 方法 | 返回 | 说明 |
|------|------|------|
| `getById(id)` | FlashCapsule? | 单条查询 |
| `observeActiveDesc()` | Flow<List<FlashCapsule>> | 未删除胶囊，createdAt 降序，isPinned 优先 |
| `observeActiveFavoritesDesc()` | Flow<List<FlashCapsule>> | 收藏的未删除胶囊 |
| `observeDeletedDesc()` | Flow<List<FlashCapsule>> | 仅 deletedAt!=null |

### 1.3 更新

**`updateExisting(id, rawContent, capsuleType): Result<Unit>`**

- 保持原有 contentMode
- syncStatus: SYNCED → PENDING_PUSH；其他状态不变
- updatedAt = now

### 1.4 删除

| 方法 | 行为 |
|------|------|
| `softDeleteById(id)` | 设置 deletedAt/updatedAt=now；已删除/不存在 → CapsuleNotFoundException |
| `deleteHardById(id)` | 删除 DB 记录，清理关联媒体文件、语音文件、TodoItem（级联） |

### 1.5 状态切换

`togglePinned(id)` / `toggleFavorite(id)` — 布尔值切换，updatedAt 更新

### 1.6 capsuleType 层次映射

| Web 颜色名 (TS) | → 桥接层 → | 核心语义名 (DB) | Android ARGB |
|----------------|-----------|----------------|--------------|
| RED | → | IMPORTANT | 0xFFE74C3C |
| ORANGE | → | TODO | 0xFFE67E22 |
| BLUE | → | FLASH | 0xFF2D6DB5 |
| GREEN | → | CHAT | 0xFF00B894 |
| PURPLE | → | INSPIRATION | 0xFF9B59B6 |

桥接映射位置：`MindDumpWebBridge.kt:431`（Web→Core）、`:444`（Core→Web）

---

## 2. 实施步骤

### 2.1 实现 CapsuleRepository

**文件**: `core/src/main/java/com/minddump/core/data/CapsuleRepository.kt`

1. 注入 FlashCapsuleDao、TodoItemDao、CapsuleMediaItemDao
2. 实现 `insertNew` — 参数校验 + 实体构建 + DAO insert
3. 实现 `insertTodoCapsule`（两种重载）— 行分割/过滤 + 拒绝媒体引用 + DAO insert
4. 实现 `upsertDraft` — id 判空分支
5. 实现 `getById` / `observeActiveDesc` / `observeDeletedDesc` — DAO 查询包装
6. 实现 `updateExisting` — 校验 + DAO update + syncStatus 升级
7. 实现 `softDeleteById` / `deleteHardById` — 状态更新 + 级联清理
8. 实现 `togglePinned` / `toggleFavorite` — 布尔切换

### 2.2 实现 Web Bridge

**文件**: `app/src/main/java/.../MindDumpWebBridge.kt`

1. 实现 `saveCapsule(json)` — 解析 JSON，调用对应 Repository 方法
2. 实现 `getCapsule(id)` / `listActiveCapsules()` — 桥接查询
3. 实现 `mapCapsuleType()` 双向映射（Web 颜色名 ↔ Core 语义名）

---

## 3. 验证清单

| # | 检查项 | 方法 |
|---|--------|------|
| 1 | insertNew(合法参数) → Result.success，返回非空 UUID | 单元测试 |
| 2 | insertNew(空内容) → Result.failure(EmptyCapsuleContentException) | 单元测试 |
| 3 | insertNew(非法 capsuleType) → IllegalArgumentException | 单元测试 |
| 4 | insertTodoCapsule("A\nB") → 2 条 TodoItem，isDone=false | 单元测试 |
| 5 | insertTodoCapsule(含媒体引用) → IllegalStateException | 单元测试 |
| 6 | observeActiveDesc 过滤 deletedAt!=null | 单元测试 |
| 7 | updateExisting(SYNCED) → syncStatus=PENDING_PUSH | 单元测试 |
| 8 | softDeleteById(已删除) → CapsuleNotFoundException | 单元测试 |
| 9 | togglePinned 两次调用，布尔值翻转 | 单元测试 |
| 10 | mapCapsuleType("RED") → "IMPORTANT"，逆映射 "IMPORTANT" → "RED" | 集成测试 |
