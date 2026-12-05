# Markdown 所见即所得与附件管理重构实施计划

## 1. 背景与目标

当前闪念编辑链路已经具备 Markdown 输入、预览、图片选择与落库能力，但仍存在影响长期演进的问题：

- 图片来源主要是 `content://` 持久权限 URI，未统一复制到本地附件仓库。
- 删除笔记后未建立“未引用图片”的生命周期回收机制。
- Markdown 编辑态仅做语法高亮，缺少“即时渲染（IR）”的 Live Preview 体验。
- 附件引用未统一为 Obsidian 友好的相对路径链接规范。

本次目标是：**在纯 Android 技术栈下，引入基于外部包（Markwon）的 Markdown 即时渲染（IR）编辑体验，并重写附件管理模式为“本地文件优先 + 可回收 + Obsidian 兼容链接”**。

约束（与需求文档保持一致）：

- 仅支持 **IR（编辑）+ 预览（只读）** 两态。
- **不考虑任何历史数据兼容/迁移**（不做旧协议解析、不做迁移脚本、不做灰度保留旧链路）。
- 编辑态允许少量 Markdown 符号残留，以换取纯安卓与低自研成本。

---

## 2. 现有实现梳理（项目内）

## 2.1 编辑器实现现状

- `MarkdownWysiwygEditor` 采用 `EditText + MarkwonEditorTextWatcher`，本质是“源码编辑 + 语法高亮”，不是富文本块级所见即所得。
- `FlashNoteScreen` 里通过 `MarkdownMediaAdapter.materializeDisplayMarkdown()` 把 token 映射成 URI，再在输入回调中逆向 `normalizeEditorMarkdownToTokens()`。
- `MarkdownReadOnlyPreview` 可通过 Markwon 渲染图片，但仅用于预览态，不是编辑态。

## 2.2 附件与引用实现现状

- `FlashNoteViewModel.onAddPickedMedia()` 当前直接保存外部 URI（并尝试 `takePersistableUriPermission`），没有统一本地 copy。
- `CapsuleRepository.upsertNoteWithMedia()` 会把临时 token 重写为 `minddump-media://<id>`，并在 `capsule_media_items` 中存储 URI 元数据。
- `CapsuleMediaItemEntity` 有 `ON DELETE CASCADE`，删除胶囊会删数据库行，但不会主动清理 URI 对应的本地文件/外部文件（也无法处理外部 URI 的真实生命周期）。

## 2.3 与需求冲突点

- 冲突 1：外部 URI 依赖系统授权，不满足“本机自持有”。
- 冲突 2：缺少附件引用计数/反向索引，无法安全清理未链接图片。
- 冲突 3：编辑态缺少 IR（即时渲染）体验。
- 冲突 4：缺少与 Obsidian 一致的链接规范与可导出目录结构。

---

## 3. 开源方案调研（纯安卓 IR）

## 3.1 候选项目

- [Markwon](https://github.com/noties/Markwon)：Android 端 Markdown 渲染库，支持 `TextView` 预览与 `MarkwonEditor`（span 驱动的编辑态预渲染）。
- 备选（不在本期范围）：WebView/JS 编辑器（如 Vditor/Milkdown/Tiptap）——与“纯安卓技术栈”约束冲突。

## 3.2 选型结论（建议）

建议采用：**`Markwon（预览） + MarkwonEditor（IR 编辑）`**。

原因：

- 项目已引入 Markwon 相关依赖（`core/editor/image/image-coil/ext-*`），接入成本低。
- IR 可通过 span 实现 Live Preview（允许少量 Markdown 符号残留），符合当前阶段“少自研代码量”的目标。
- 预览态可复用现有 `MarkdownReadOnlyPreview`，图片加载继续使用 Coil。

备注：

- 若未来需要“正文内图片块级组件编辑/拖拽/复杂结构化内容”，需重新评估 WebView/富文本内核方案。

---

## 4. 重构总体方案

## 4.1 编辑内核收敛（IR + 预览）

- 编辑器对外值统一为“Markdown 字符串”。
- 编辑态（IR）：保留 `EditText` 输入，但将“语法高亮/渲染”收敛为 `MarkwonEditorTextWatcher.withPreRender(...)`。
- 预览态（只读）：继续使用 `MarkdownReadOnlyPreview`（`Markwon.setMarkdown`）。
- 删除/减少自研高亮实现（例如 `MarkdownIdeTokenHighlighter`）以降低维护成本。

## 4.2 附件模型重写（本地优先）

- 所有图片导入统一 copy 到应用私有目录，例如：
  - `files/attachments/<yyyy>/<MM>/<sha256>.<ext>`
- 数据库存储从“外部 URI 直连”调整为“本地相对路径 + 元信息”：
  - `relativePath`、`mimeType`、`sizeBytes`、`sha256`（可选）、
  - `ownerCapsuleId`（可空，支持草稿态）、
  - `status`（active/unlinked/deleted）。
- Markdown 中图片链接统一为 Obsidian wikilink（不带 `./`）：
  - `![[attachments/2026/04/<sha256>.<ext>]]`

## 4.3 Obsidian 兼容策略

- 默认输出 Obsidian wikilink（`![[attachments/...]]`）。
- 本期不做历史兼容与过渡期读取策略（不处理旧协议/旧格式）。

## 4.4 删除与垃圾回收（GC）

- 笔记删除后，不直接粗暴删文件，走两段式：
  1. 标记附件 `unlinked`；
  2. GC 任务扫描“无任何笔记引用且超过保留期”的文件并删除。
- 引用对账以“删除笔记后触发”为最低要求；可按需要扩展到“保存时对账”。
- 编辑态图片可见与操作优先依赖附件缩略图条（media strip）与预览态渲染，避免在 `EditText` 内实现复杂图片块编辑。

---

## 5. 分阶段落地计划

### Phase 0：设计与基线（0.5 天）

- 冻结当前编辑与附件行为基线（保存、删除、回显、撤销）。
- 确认新链接规范（Obsidian wikilink）与导出目录结构。
- 确认 IR/预览两态交互（顶部撤销+插图、键盘跟随格式栏、预览切换）。

### Phase 1：附件本地化基础设施（1.5 天）

- 新建 `AttachmentStorageService`（导入、命名、落盘、删除、hash）。
- 统一入口：图库、相机、系统分享都走本地 copy。
- 引入附件表字段/新表（含 Room migration）。

### Phase 2：链接规范与编辑写入收敛（1 天）

- 写入统一为 Obsidian wikilink：`![[attachments/...]]`。
- 若 Markwon 对 wikilink 渲染不稳定，可仅在 UI 层做轻量显示转换（`![[path]]` ↔ `![](path)`），不改变存储格式。

### Phase 3：IR 编辑体验落地（纯安卓）（1 天）

- 简化 `MarkdownWysiwygEditor`：移除自研 token 高亮链路，收敛为 `MarkwonEditorTextWatcher.withPreRender(...)`。
- 复用现有预览模式：保持 `MarkdownReadOnlyPreview`。
- 编辑态图片操作：补齐/收敛附件缩略图条菜单（预览/删除/导出分享）。

### Phase 4：删除回收与稳定性（1 天）

- 实现附件引用对账与 `unlinked` 标记流程。
- 实现触发式 GC（删除笔记后触发 + 设置页手动“立即清理”）。
- 处理异常场景：导入失败、写盘失败。

### Phase 5：收口（0.5 天）

- 删除无用的历史编辑链路与多余开关（不做灰度双链路）。

---

## 6. 代码改造范围（建议）

- 编辑 UI：
  - `feature/flashnote/ui/MarkdownWysiwygEditor.kt`（保留或降级）
  - `feature/flashnote/ui/FlashNoteScreen.kt`
- 媒体桥接：
  - `feature/flashnote/ui/MarkdownMediaAdapter.kt`（收敛到新链接规范；本期不做历史兼容分支）
  - `feature/flashnote/ui/FlashNoteViewModel.kt`
- 仓储与数据库：
  - `feature/capsule/data/CapsuleRepository.kt`
  - `feature/capsule/data/local/CapsuleMediaItemEntity.kt`
  - `feature/capsule/data/local/CapsuleMediaItemDao.kt`
  - `feature/flashnote/data/local/MindDumpDatabase.kt`（版本升级与 migration）
- 分享与导入：
  - `feature/share/data/SharedMediaImporter.kt`（复用到统一附件导入服务）

---

## 7. 验收标准

## 7.1 功能验收

- Markdown 编辑态具备 IR（即时渲染）体验（允许少量符号残留）。
- Markdown 编辑态图片可见：附件缩略图条可见且可操作；预览态可渲染图片。
- 新增图片全部落盘到 app 私有目录。
- 删除笔记后，未被其他笔记引用的图片可在 GC 后被清理。
- 写入统一为 Obsidian wikilink：`![[attachments/...]]`；并支持导出为 md + attachments 目录结构。

## 7.2 数据安全

- DB migration 可重复执行并可回滚。
- 崩溃恢复后不会产生大量孤儿文件或死链接。

## 7.3 性能体验

- 打开编辑页首帧不明显劣化（目标不高于当前 +20%）。
- 连续插入多图时无明显卡死。
- 不引入 WebView/JS Bridge（纯安卓实现）。

---

## 8. 风险与应对

- IR 编辑稳定性（span 渲染）：
  - 控制 IR 范围：优先覆盖常见语法（标题/列表/引用/代码/链接），避免追求完整富文本块编辑。
  - 允许少量符号残留，减少自研解析与编辑器复杂度。
- wikilink 渲染差异：
  - 若 Markwon 对 `![[...]]` 支持不佳，可在 UI 层做轻量转换，仅影响显示，不改变存储格式。

---

## 9. 交付物

- 本实施计划文档（当前文件）。
- 架构设计说明（IR/预览两态 + 附件生命周期状态图）。
- 改造后回归清单（保存/删除/导入/导出/GC）。

---

## 10. 阶段执行记录（KISS / Unix）

### 10.1 已完成

- **Phase 1（编辑器高亮链路收敛）**
  - 删除 `MarkdownIdeTokenHighlighter`，编辑态高亮仅保留 `MarkwonEditorTextWatcher.withPreRender(...)`。
  - 移除 `org.jetbrains:markdown` 依赖与对应版本目录项。
  - 清理失效的 `NotepadMarkdownSyntaxColors` 主题对象，避免死代码残留。

- **Phase 2（最小核心：wikilink + 本地附件导入）**
  - `MarkdownMediaAdapter` 切换为 `![[attachments/...]]` 主协议，保留 legacy `minddump-media://` 读取兼容。
  - 新增 `AttachmentLocalStore`：图片统一导入到 `files/attachments/yyyy/MM/sha256.ext`，按内容 hash 去重。
  - `FlashNoteViewModel` 与 `SharedMediaImporter` 改为统一走本地附件导入器。
  - 编辑器显示层实现 wikilink 与本地 file URI 双向转换（仅 UI 适配，不改变存储目标协议）。
  - 修复并发导入覆盖问题（串行互斥）与“正文删图后缩略图未同步”问题。

- **Phase 3（缩略图菜单交互收敛）**
  - `FlashNoteEditorMediaStrip` 缩略图点击改为操作菜单，补齐 **预览 / 删除 / 分享** 三个入口。
  - 新增缩略图预览对话框（沉浸式查看）与系统分享面板接入。
  - `file_paths.xml` 增加 `files/attachments` 暴露路径，分享时统一走 `FileProvider`。

- **Phase 4（删除对账与本地附件回收）**
  - `CapsuleRepository` 在媒体替换、单项删除、硬删除、回收站 purge 场景新增“无引用本地附件删除”。
  - 清理策略仅作用于 `app files/attachments` 下的本地文件，且要求数据库引用计数（按 URI 计数）为 0。
  - 相关写路径收敛到事务内执行，文件删除在事务成功后触发，避免失败回滚时误删物理文件。

### 10.2 待完成（后续阶段）

- （当前迭代已全部完成，后续新增需求按新阶段追加。）

### 10.3 已完成（Phase 5）

- **Phase 5（单笔记导出）**
  - 编辑页顶部新增“导出笔记”入口，导出为 zip（包含 `.md + attachments/`）。
  - 导出打包仅收集当前正文里实际引用到的附件文件，避免冗余携带无关媒体。
  - 对 legacy `minddump-media://` 引用在导出 markdown 中转换为 `![[attachments/...]]`，确保 Obsidian 可用。
  - 导出文件通过系统分享面板交付，继续沿用 `FileProvider` 受控外发。

### 10.4 本轮明确不做（防止过度设计）

- 不引入新富文本内核，不做 WebView/JS 编辑器。
- 不做图片高级编辑（裁剪/旋转/滤镜/拖拽块编辑）。
- 不在本轮引入复杂后台任务框架（如 WorkManager 定时 GC）。
