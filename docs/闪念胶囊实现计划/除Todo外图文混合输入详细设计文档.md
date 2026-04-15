# 除 Todo 外支持图文混合输入详细设计文档

## 1. 文档目的

本文档用于指导 MindDump 在现有“闪念胶囊”能力上新增**图文混合输入**能力，并明确以下边界：

- `TODO`（`ContentModeValues.TODO`）保持纯文本待办，不支持图片。
- 其他胶囊类型（`RED`、`YELLOW`、`GREEN`、`BLUE`）在 `NOTE` 模式下支持“文字 + 图片”组合输入与持久化。
- 图片元数据存储在数据库媒体表 `capsule_media_items` 中，正文 `flash_capsules.content` 使用 Markdown 语法引用图片。

文档提供可直接执行的实现方案，覆盖数据结构、迁移策略、交互流程、代码改造点、测试与验收标准。

---

## 2. 现状分析（基于当前代码）

### 2.1 数据层现状

- 胶囊主表：`flash_capsules`（实体：`FlashCapsuleEntity`）
  - 关键字段：`content`（纯文本）、`contentMode`、`voiceRecordingPath`
  - 无图片或附件相关字段/子表。
- Todo 子表：`capsule_todo_items`（实体：`TodoItemEntity`）
  - 仅保存待办文本内容及完成状态。
- 数据库版本：`MindDumpDatabase` 当前 `version = 8`。

### 2.2 业务层现状

- `CapsuleRepository` 已区分 `NOTE` 与 `TODO` 的写入路径：
  - `insertNew` / `upsertDraft` / `updateExisting`：NOTE 文本路径
  - `insertTodoCapsule` / `replaceTodoItems`：TODO 清单路径
- 语音能力通过 `voiceRecordingPath` 关联 WAV 文件，属于“整条胶囊级附件”，并非图文内联结构。

### 2.3 UI 层现状

- NOTE 编辑器：`CapsuleInputBar`（`OutlinedTextField`，纯文本）。
- TODO 编辑器：`FlashTodoChecklistSection`（行级文本）。
- 不存在图片选择器、图片网格预览、图片持久化状态。

---

## 3. 目标与非目标

## 3.1 目标

1. NOTE 支持多图附件与文本并存（图文混合）。
2. 支持创建、编辑、删除图片附件。
3. 覆盖导航编辑与 Overlay 自动保存两条链路。
4. 保持现有 Todo 逻辑不变，并显式禁止 Todo 写图。

## 3.2 非目标（本期不做）

1. TODO 模式图片支持。
2. 图片云同步、跨端分发。
3. 拍照入口（首期优先系统相册选择）。
4. 图片标注、裁剪、滤镜、OCR。
5. 完整富文本编辑器（本期仅支持 Markdown 子集，不做所见即所得富文本编辑器）。

---


## 4.2 方案 B：新增媒体子表（推荐）

- 优点：
  - 与 `capsule_todo_items` 模式一致，可维护性高；
  - 数据检索清晰，删除级联简单；
  - 可在正文保留 Markdown 语义，同时在结构化表内存储图片元数据，便于检索与治理；
  - 便于后续扩展多媒体类型。
- 决策：**采用方案 B**。

---

## 5. 数据模型设计

## 5.1 新增实体：`CapsuleMediaItemEntity`

表名：`capsule_media_items`

建议字段：

- `id: Long`（PK，自增）
- `capsuleId: Long`（FK -> `flash_capsules.id`, `ON DELETE CASCADE`）
- `uri: String`（持久化 content uri）
- `mimeType: String`
- `width: Int?`
- `height: Int?`
- `sizeBytes: Long?`
- `sortOrder: Int`
- `createdAt: Long`
- `updatedAt: Long`

索引建议：

- `index_capsule_media_items_capsuleId`
- `index_capsule_media_items_capsuleId_sortOrder`

## 5.2 领域模型

新增 `CapsuleMediaItem`（domain），供 ViewModel 与 UI 消费。

## 5.3 与 `FlashCapsule` 的关系

- `FlashCapsule.content` 存储 Markdown 正文；
- 图片通过 `repository` 从 `capsule_media_items` 查询并按 `capsuleId` 组装；
- Markdown 中图片通过媒体引用协议关联到媒体表记录；
- 列表页若需首图，可增加聚合查询或在 ViewModel 层拼接。

## 5.4 Markdown 图片语法约定（新增）

正文内容采用 Markdown 子集，图片使用以下标准语法：

```markdown
![alt文本](minddump-media://<mediaId>)
```

约定说明：

- `minddump-media://<mediaId>` 为应用内部媒体引用协议，`mediaId` 对应 `capsule_media_items.id`。
- `alt文本` 可为空，但建议默认写入文件名或“图片N”以提升可读性与无障碍体验。
- 非图片文本继续按普通 Markdown 文本处理，不强制用户使用 Markdown 标题/列表。

示例：

```markdown
今天的灵感记录如下：

![会议白板](minddump-media://1024)
下一步验证 A/B 两个方案。
```

---

## 6. 数据库迁移方案

## 6.1 版本升级

- `MindDumpDatabase.version: 8 -> 9`
- 新增 `MIGRATION_8_9`

## 6.2 迁移 SQL（建议）

1. 创建 `capsule_media_items`；
2. 创建索引；
3. 历史数据无需回填（旧数据默认无图片，`content` 可继续视为纯文本 Markdown）。

## 6.3 兼容性

- 升级后老用户数据保持不变；
- 未添加图片的 note 行为与现状一致；
- Todo 表与逻辑无结构变化。

---

## 7. Repository 与 DAO 设计

## 7.1 DAO 能力

新增 `CapsuleMediaItemDao`：

- `observeByCapsuleId(capsuleId: Long): Flow<List<CapsuleMediaItemEntity>>`
- `listByCapsuleIdSync(capsuleId: Long): List<CapsuleMediaItemEntity>`
- `insertAll(items: List<CapsuleMediaItemEntity>)`
- `deleteByCapsuleId(capsuleId: Long)`
- `deleteById(id: Long)`
- `updateSortOrder(id: Long, sortOrder: Int, updatedAt: Long)`（可选）

## 7.2 Repository 能力

在 `CapsuleRepository` 增加：

- `observeMediaItems(capsuleId: Long): Flow<List<CapsuleMediaItem>>`
- `listMediaItemsSync(capsuleId: Long): List<CapsuleMediaItem>`
- `replaceMediaItems(capsuleId: Long, items: List<MediaDraft>): Result<Unit>`
- `appendMediaItems(capsuleId: Long, items: List<MediaDraft>): Result<Unit>`
- `removeMediaItem(mediaId: Long): Result<Unit>`
- `renderMarkdownWithMedia(capsuleId: Long): Result<String>`（可选，输出含 `minddump-media://id` 的正文）
- `validateMarkdownMediaReferences(content: String, capsuleId: Long): Result<Unit>`

## 7.3 业务约束（强制）

- 当胶囊 `contentMode == TODO` 时，`append/replace` 直接返回失败：
  - `IllegalStateException("todo_mode_media_not_supported")`
- `content` 中出现 `minddump-media://id` 时，必须存在同 `capsuleId` 的媒体记录；否则保存失败并返回校验错误。
- Repository 层必须二次校验，防止 UI 绕过导致脏数据。

---

## 8. ViewModel 设计（`FlashNoteViewModel`）

## 8.1 新增状态

- `noteMediaItems: StateFlow<List<FlashMediaEditorItem>>`
- `pendingPickedUris: MutableList<Uri>`（可选中间态）

其中 `FlashMediaEditorItem` 建议字段：

- `id: Long?`（已入库有 id）
- `uri: String`
- `mimeType: String`
- `sortOrder: Int`
- `isPersisted: Boolean`
- `altText: String`

## 8.2 新增事件

- `onAddPickedMedia(uris: List<Uri>)`
- `onRemoveMedia(itemIdOrUri: ...)`
- `onReorderMedia(...)`（可选，首期可不做）
- `insertMarkdownMediaReference(mediaId: Long, altText: String)`（将图片引用插入当前光标位置）

## 8.3 模式切换规则

1. NOTE -> TODO：
   - 若存在图片，弹确认对话框（建议默认“取消切换”）。
   - 若用户确认清空图片，再切换 TODO。
2. TODO -> NOTE：
   - 允许进入 NOTE 并恢复图片入口。

## 8.4 指纹/自动保存改造

当前 `buildNavEditFingerprint()` 仅包含文本和 Todo 行，需要追加媒体摘要：

- 建议拼接：`media=[uri1#order1|uri2#order2|...]`
- 同时应包含 Markdown 内容哈希：`contentMd5=<...>`，保证“只改图片引用文本”也触发保存。
- 目标：图片增删也能触发 autosave。

---

## 9. UI 设计

## 9.1 编辑器区域（NOTE）

在 `CapsuleInputBar` 下方新增“图片附件区”，并在输入框中维护 Markdown 图片引用：

1. 顶部工具行：`添加图片` 按钮 + 已选数量。
2. 网格区：显示缩略图、删除按钮、失败占位。
3. 限制提示：达到上限（如 9 张）时禁用添加并给出提示。
4. 插图行为：用户选图后自动在正文插入 `![alt](minddump-media://id)` 引用。

## 9.2 TODO 视图

- 保持 `FlashTodoChecklistSection` 原样；
- 不显示图片入口，不显示附件网格。

## 9.3 列表页展示（可选增强）

- `FlashNoteListScreen` 行首展示首图缩略图（若有）；
- 保留文本首行作为主要信息；
- 性能优先：缩略图小尺寸加载。

---

## 10. 图片选择与 URI 权限

## 10.1 选择器

采用 `ActivityResultContracts.PickMultipleVisualMedia`。

## 10.2 URI 持久权限

对每个返回 URI 调用 `takePersistableUriPermission`（在可用场景下）。

## 10.3 异常处理

- URI 失效时：
  - UI 显示“图片不可访问”占位；
  - 提供“移除该图片”操作；
  - 保存时不阻断其他内容保存（但可提示部分失败）。
- Markdown 中的无效 `minddump-media://id` 引用在保存时必须提示并阻断提交（避免脏引用）。

---

## 11. 保存流程设计

## 11.1 新建 NOTE（无 id）

1. 先插入 `flash_capsules` 获取 `capsuleId`；
2. 再批量写入 `capsule_media_items`；
3. 将 `content` 中的临时引用（如 `minddump-media://temp-uuid`）解析为真实 `mediaId`；
4. 回写最终 Markdown 到 `flash_capsules.content`；
5. 完成后更新 ViewModel 内部已持久化状态。

## 11.2 编辑 NOTE（已有 id）

1. 更新 `flash_capsules.content`（Markdown）；
2. 根据策略更新媒体：
   - 首期建议 `replaceMediaItems`（先删后插，简单可靠）；
   - 后续可优化为差量更新。
3. 执行 Markdown 引用校验：正文中的 `minddump-media://id` 必须都存在。

## 11.3 Overlay 自动保存

统一走 `persistOverlayCapsuleDraftLocked`，Markdown 文本与媒体同一保存周期触发。

---

## 12. 性能与稳定性要求

1. 编辑页缩略图不加载原图尺寸，避免 OOM。
2. 列表页只加载首图，且使用小尺寸请求。
3. 写库操作放 IO 线程，避免主线程阻塞。
4. 自动保存防抖继续有效（当前 450ms/600ms 机制保留）。
5. Markdown 渲染阶段需做缓存，避免每次输入都全量解析媒体引用。

---

## 13. 代码改造清单

## 13.1 必改（高优先级）

- `app/src/main/java/com/example/minddump/feature/flashnote/data/local/MindDumpDatabase.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/data/local/`（新增 media entity/dao）
- `app/src/main/java/com/example/minddump/feature/capsule/data/CapsuleRepository.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/ui/components/CapsuleUiComponents.kt`
- `app/src/main/java/com/example/minddump/app/navigation/AppNavHost.kt`

## 13.2 可选增强

- `app/src/main/java/com/example/minddump/feature/flashnote/domain/FlashNoteItem.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteListScreen.kt`
- `app/build.gradle.kts`（新增 `coil-compose`）
- `app/src/main/res/values/strings.xml`（图片相关文案）

---

## 14. 测试策略

## 14.1 单元测试（Repository/DAO）

1. NOTE + 图片插入成功。
2. TODO 模式写图失败。
3. `replaceMediaItems` 后顺序正确。
4. 删除 capsule 后 media 级联删除。
5. `content` 中 Markdown 引用与媒体表一致性校验通过。

## 14.2 ViewModel 测试

1. NOTE 添加/删除图片触发指纹变化和自动保存。
2. TODO 不允许添加图片。
3. NOTE -> TODO 存在图片时触发确认逻辑。
4. 选图后自动插入 `![alt](minddump-media://id)`。

## 14.3 UI 测试

1. 选择图片后编辑器展示缩略图。
2. 保存后重开可回显图片。
3. 图片删除后即时从界面和数据库消失。
4. Markdown 正文渲染与图片顺序一致。

## 14.4 回归测试重点

- 语音输入流程（`voiceRecordingPath`）不回归。
- Todo 清单编辑、勾选、保存不回归。
- Overlay 自动保存与取消流程不回归。

---

## 15. 验收标准（DoD）

1. NOTE 模式可选择多张图片并与文本共同保存。
2. TODO 模式无图片入口，且后端拒绝写图。
3. 自动保存路径可保存 Markdown 与图片变更。
4. 应用重启后图片可正常回显（URI 有效）。
5. 正文 `content` 中图片均以 `![alt](minddump-media://id)` 形式持久化。
6. 至少通过：DAO + ViewModel + 关键 UI 用例。

---

## 16. 风险与应对

1. **URI 失效风险**：持久权限 + 占位与清理机制。
2. **自动保存遗漏风险**：媒体加入 fingerprint，保存入口统一。
3. **模式混写风险**：Repository 强校验 TODO 禁图。
4. **性能风险**：缩略图加载策略、数量上限、IO 异步化。

---

## 17. 里程碑建议

## M1（1-2 天）

- 完成数据表、迁移、DAO、Repository 基础能力。

## M2（2-3 天）

- 完成 NOTE 编辑页选图、预览、删除、保存。

## M3（1-2 天）

- 完成 Overlay 自动保存链路适配、模式切换保护。

## M4（1-2 天）

- 完成测试、性能优化、文案与验收。

---

## 17.1 多 Auto Agent 分阶段执行与监督机制（新增）

为降低上下文污染与阶段串扰，本项目按里程碑采用“**执行 Agent** + **监督 Agent（Premium）**”双层机制：

1. 每个阶段使用一组新的 Auto Agent 上下文执行，不复用上一阶段的执行会话。
2. 每个阶段结束后，必须启动**全新上下文**的 Premium Agent 做监督审查。
3. Premium Agent 不参与实现，只做架构一致性检查、边界条件检查、回归风险评估与代码审查。
4. 未通过监督审查的阶段不得进入下一阶段。

### 17.1.1 角色分工

- 执行 Agent（Auto）：
  - 负责按本阶段目标实现代码、补测试、修复本阶段缺陷。
  - 输出阶段变更说明、关键设计取舍、待确认问题。
- 监督 Agent（Premium，新上下文）：
  - 只基于当前代码与阶段目标做独立评估，避免“自审偏差”。
  - 输出结构化审查结论：阻断问题 / 建议优化 / 可放行结论。

### 17.1.2 阶段门禁（Stage Gate）

每个阶段完成后执行以下 Gate，全部通过才可进入下一阶段：

1. 功能 Gate：阶段目标功能可用（含主链路演示）。
2. 质量 Gate：相关单测/集成测试通过，无新增关键回归。
3. 约束 Gate：确认 TODO 禁图、Markdown 引用一致性、自动保存链路约束未被破坏。
4. 审查 Gate：Premium Agent 代码审查通过。

### 17.1.3 与里程碑的映射

- M1 完成后：重点审查数据库迁移安全性、Repository 约束完整性。
- M2 完成后：重点审查 UI/状态一致性、图片插入与删除的持久化正确性。
- M3 完成后：重点审查 Overlay 自动保存、防抖与模式切换回归风险。
- M4 完成后：重点审查验收覆盖率、性能风险与发布可用性。

### 17.1.4 审查输出模板（建议）

Premium Agent 每阶段统一输出：

1. `结论`：Pass / Pass with conditions / Blocked
2. `阻断问题`：按严重级别列出（必须修复）
3. `风险清单`：潜在回归点与建议补测项
4. `建议改进`：非阻断优化建议
5. `放行建议`：是否允许进入下一阶段

### 17.1.5 执行计划（多 Auto Agent + 新上下文 Premium 监督）

为确保“并行提效”与“阶段质量”同时成立，采用如下固定执行编排：

1. `阶段启动`：
   - 新建本阶段任务卡，只引用本阶段目标与 DoD，不夹带上阶段实现细节。
   - 指定 1 名编排 Agent（Auto）负责拆包、分配、汇总，不直接提交业务代码。
2. `并行实现`：
   - 至少 2 名执行 Agent（Auto）并行处理（建议按数据层 / 状态层 / UI 层拆分）。
   - 每名执行 Agent 使用独立上下文，只处理自己的子任务与测试。
3. `阶段内集成`：
   - 编排 Agent 汇总变更，执行一次本地集成检查（编译、单测、关键流程自测）。
   - 形成阶段候选版本（含变更说明、测试结果、已知风险）。
4. `监督审查（必须新上下文）`：
   - 启动 1 名 Premium Agent，使用**全新上下文**做独立审查，不复用任何执行会话。
   - 输入仅包含：阶段目标、差异范围、测试证据、风险清单。
5. `问题回路`：
   - 若结论为 `Blocked` 或 `Pass with conditions`，回到执行 Agent 修复后再次触发 Premium 复审。
   - 单阶段最多进行 2 轮复审；超过 2 轮需人工评审是否重拆任务。

建议每个里程碑采用以下最小编组：

- M1：2 Auto（Migration/DAO + Repository）+ 1 Premium（迁移与约束审查）
- M2：3 Auto（ViewModel + 编辑器 UI + 图片权限/异常）+ 1 Premium（交互一致性审查）
- M3：2 Auto（Overlay 自动保存 + 模式切换保护）+ 1 Premium（回归与稳定性审查）
- M4：2 Auto（测试补齐 + 性能/文案收口）+ 1 Premium（发布前总审查）

每阶段的交付物必须完整归档：

1. `实现清单`：本阶段改动文件与核心设计点
2. `测试证据`：执行命令、结果摘要、失败项处理记录
3. `审查报告`：Premium 审查结论与阻断问题闭环记录
4. `放行记录`：是否进入下一阶段及责任人确认

---

## 18. 开发实施顺序（建议）

1. 先落库：Entity/DAO/Migration/Repository。
2. 再落状态：ViewModel 的媒体状态与指纹。
3. 再落交互：UI 选图与附件网格。
4. 最后收口：测试、回归、文档更新。

---

## 19. 后续可扩展方向

1. 拍照入口（`TakePicture`）；
2. 图片拖拽排序；
3. 图片压缩与本地缓存副本；
4. 图片 OCR 提取文本；
5. 图文富排版（正文内插图锚点）。

---

## 20. 结论

采用“**Markdown 正文 + 媒体子表**”是当前代码结构下成本最低且扩展性最好的方案。  
图片文件信息存储在 `capsule_media_items`，正文通过 `![alt](minddump-media://id)` 引用，实现结构化存储与可读文本语义兼顾。通过在 Repository 层硬限制 TODO 禁图、在 ViewModel 指纹中纳入媒体变化、以及统一自动保存链路，可以在不破坏现有语音与 Todo 功能的前提下，安全实现“除 Todo 外图文混合输入”。
