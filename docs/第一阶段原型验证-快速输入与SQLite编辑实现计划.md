l# 第一阶段原型验证实现计划（长按音量下键快速输入 + SQLite 持久化 + 编辑）

状态：`可执行草案`

更新时间：`2026-04-06`

适用范围：`阶段 1 原型验证`（主触发入口为“长按音量下键”，以“可用闭环”为目标，不做复杂同步和多端能力）

---

## 1. 目标与验收口径

### 1.1 本阶段目标

1. 用户可通过“长按音量下键”触发快速输入界面，并将内容成功保存到本地 SQLite。
2. 用户可查看历史输入列表并进入编辑态，修改后可正确覆盖原记录。
3. 保存和编辑具备基础异常处理与反馈（成功提示、失败不丢输入）。

### 1.2 验收标准（必须全部满足）

- 长按音量下键可稳定拉起输入界面，且一次长按仅触发一次输入容器。
- 新增一条记录后，重进页面仍可在历史列表看到该记录。
- 编辑任意一条历史记录后，列表内容立即刷新并显示最新文本。
- 空内容不可保存（新增/编辑都拦截）。
- SQLite 写入失败时，界面提示错误且保留用户当前输入。

---

## 2. 方案原则

- **数据库实现方式**：采用 `Room`（底层仍是 SQLite），降低 SQL 拼接和迁移风险。
- **架构路径**：`UI -> ViewModel -> Repository -> DAO -> Room(SQLite)`。
- **先闭环后优化**：先实现单表 + 基础 CRUD；搜索、标签、软删除等放后续阶段。
- **触发优先级**：默认主入口为 `volume_key_long_press`（长按音量下键），`tile/notification` 仅作为降级入口。
- **兼容现有入口**：`FlashNoteScreen` 与胶囊输入容器复用同一保存逻辑，避免双份实现。

---

## 3. 功能范围

### 3.1 In-Scope（本阶段完成）

- 长按音量下键触发快速输入并保存（Create）。
- 历史列表读取（Read）。
- 历史记录编辑（Update）。
- 基础校验与反馈。

### 3.2 Out-of-Scope（本阶段不做）

- 删除/回收站。
- 云同步与冲突合并。
- 富文本、图片附件、语音转写。
- 多维筛选和全文检索。

---

## 4. 代码改动清单（文件级）

## A. 新增（建议）

- `app/src/main/java/com/example/minddump/feature/flashnote/data/local/FlashNoteEntity.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/data/local/FlashNoteDao.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/data/local/MindDumpDatabase.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/data/FlashNoteRepository.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/domain/FlashNoteItem.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteListScreen.kt`（历史列表 + 编辑入口）

## B. 修改（建议）

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
  - 接入 `ViewModel` 保存动作。
  - 支持“新增态/编辑态”共用输入组件。
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleOverlayContent.kt`
  - 保存按钮接统一保存逻辑与状态反馈。
- `app/src/main/java/com/example/minddump/di/AppModule.kt`
- `app/src/main/java/com/example/minddump/di/RepositoryModule.kt`
  - 注入 `RoomDatabase/Dao/Repository/ViewModel` 依赖。

---

## 5. 数据模型与数据库设计

### 5.1 表结构（`flash_notes`）

字段建议：

- `id: Long`（主键，自增）
- `content: String`（非空，记录文本）
- `source: String`（记录来源，如 `volume_key_long_press/tile/notification/manual`）
- `createdAt: Long`（毫秒时间戳）
- `updatedAt: Long`（毫秒时间戳，编辑时更新）

### 5.2 DAO 能力

- `insert(note): Long`
- `update(note): Int`
- `getById(id): FlashNoteEntity?`
- `observeAllDesc(): Flow<List<FlashNoteEntity>>`

### 5.3 Repository 职责

- 将 Entity 转为 UI 友好模型（`FlashNoteItem`）。
- 统一输入校验（trim 后空字符串直接拒绝）。
- 统一异常封装（返回成功/失败结果给 ViewModel）。

---

## 6. 交互与页面流程

### 6.1 快速输入新增流程

1. 用户长按音量下键，系统拉起快速输入页（胶囊或降级容器）。
2. 点击“保存”后进入 `isSaving=true`。
3. `ViewModel.saveNewNote(content, source = "volume_key_long_press")` 调用 Repository 写库。
4. 成功：关闭输入页并提示“已保存”；失败：保留文本并提示错误。

### 6.2 历史编辑流程

1. 历史列表点击某条记录进入编辑态（带 `noteId`）。
2. 输入框预填原始内容。
3. 点击“保存修改”调用 `ViewModel.updateNote(noteId, newContent)`。
4. 更新成功后返回列表并刷新该项（`updatedAt` 更新）。

### 6.3 编辑态 UI 规则

- 标题区分：新增态“快速记录”，编辑态“编辑记录”。
- 主按钮文案区分：新增“保存”，编辑“保存修改”。
- 编辑态允许取消，取消后不落库。

---

## 7. 实施步骤（建议 4 个工作日）

## D1：搭建 SQLite（Room）基础层

- 新建 `Entity/Dao/Database`。
- 在 DI 中完成 `Database/Dao/Repository` 注入。
- 本地验证：插入一条假数据并可读回。

完成判定：数据库可创建，CRUD 中 `Create/Read` 可用。

## D2：接入快速输入保存

- 新建 `FlashNoteViewModel`，实现保存状态与错误态。
- 将 `VolumeKeyAccessibilityService` 主链路确认到“长按音量下键 -> 快速输入容器”。
- `FlashNoteScreen` 与胶囊保存按钮接入 ViewModel。
- 增加空输入拦截与基础提示。

完成判定：输入后可持久化，重进页面数据不丢失。

## D3：实现历史列表与编辑

- 新建历史列表页（`Flow<List<...>>` 实时观察）。
- 增加“进入编辑态”能力，完成 `update` 链路。
- 编辑成功后列表自动刷新。

完成判定：任一记录可编辑并正确覆盖原记录。

## D4：回归与文档收口

- 冒烟回归：新增、编辑、空输入、异常提示。
- 补齐最小测试（DAO + ViewModel）。
- 更新验收清单与已知风险。

完成判定：核心场景无阻断问题，可演示可回归。

---

## 8. 测试计划（最小集）

### 8.1 单元测试

- `FlashNoteRepositoryTest`
  - 空输入拒绝。
  - 新增后数据字段正确（时间戳、source）。
- `FlashNoteViewModelTest`
  - 保存中状态切换正确。
  - 数据库异常时返回错误态且不清空输入。

### 8.2 仪器化/集成测试

- `FlashNoteDaoTest`
  - `insert -> query` 正确。
  - `update` 后内容与 `updatedAt` 正确变化。

### 8.3 手工验收用例

- 长按音量下键触发 3 次快速输入，保存后重启应用仍存在。
- 编辑第 2 条记录，返回列表显示修改后的内容。
- 输入仅空格点击保存，提示不可保存且不写库。

---

## 9. 风险与应对

| 风险 | 影响 | 应对 |
|---|---|---|
| 数据库迁移策略缺失 | 后续版本升级可能崩溃 | 阶段 1 固定 `version=1`，阶段 2 明确 migration 方案 |
| 双入口保存逻辑分叉（页面与胶囊） | 行为不一致、难维护 | 两入口统一调用同一 ViewModel/Repository |
| UI 保存状态未锁定 | 重复点击造成重复写入 | `isSaving` 期间禁用按钮并防抖 |
| 编辑覆盖错误记录 | 数据污染 | 编辑流程必须持有 `noteId`，更新前先读再写 |

---

## 10. 完成定义（DoD）

- 快速输入新增与历史编辑均可稳定落库（SQLite）。
- 新增与编辑具备基础输入校验、成功提示、失败兜底。
- 至少覆盖 DAO 与 ViewModel 的最小测试。
- 文档与代码一致，可直接进入下一阶段（删除/筛选/同步）扩展。

