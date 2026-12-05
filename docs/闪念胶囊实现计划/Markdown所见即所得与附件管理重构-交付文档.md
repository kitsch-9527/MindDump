# Markdown 所见即所得与附件管理重构-交付文档

## 1. 本次交付结论

本次按“分阶段实现 + 独立审计”执行，已完成：

- IR 编辑链路收敛（移除自研 token 高亮，保留 MarkwonEditor 预渲染）。
- 附件本地化（`files/attachments/yyyy/MM/sha256.ext`）与 wikilink 主协议（`![[attachments/...]]`）。
- 缩略图菜单交互（预览 / 删除 / 分享）落地。
- 删除/替换/硬删/回收站 purge 场景的本地附件回收（仅删除无引用且位于 app 附件目录的文件）。
- 单笔记导出链路：编辑页一键导出 zip，内容包含 `.md + attachments/`，并通过系统分享面板输出。

## 2. 阶段执行记录（多 Agent）

### Phase A：编译阻断修复（composer 2）

- 修复 `AttachmentLocalStore` 注释导致的 Kotlin 词法问题（触发误报语法错误）。
- 修复 `MarkdownMediaAdapter.parseRefs` 返回类型问题（`Sequence` -> `List`）。
- 清理调用点连锁编译错误。

### Phase A 审计（Premium）

- 审计发现并修复：legacy `minddump-media://` 与 `attachments/...` token 映射边界回归。
- 增补 `MarkdownMediaAdapter` 针对角括号 URI 等场景测试。

### Phase B：缩略图菜单（composer 2）

- `FlashNoteScreen` 中缩略图点击弹出菜单，包含：
  - 预览大图
  - 删除图片
  - 分享图片
- 分享链路对 `file://` 统一转 `FileProvider`，并配置 `file_paths.xml` 暴露 `files/attachments`。

### Phase B 审计（Premium）

- 收紧分享安全边界：仅允许 `filesDir/attachments` 下的本地附件通过 `FileProvider` 外发。
- 保留 `content://` 原生分享路径，不做额外篡改。

### Phase C：回收对账（composer 2）

- 在 `CapsuleRepository` 中覆盖回收触发点：
  - 笔记媒体替换
  - 单媒体删除
  - hard delete
  - soft-delete purge
  - note -> todo 媒体清空
- 删除条件：
  - URI 属于 app 私有附件目录
  - 数据库中无其他媒体行引用（`countByUri == 0`）

### Phase C 审计（Premium）

- 修复潜在误删风险：对 `file://.../attachments/...` 做 canonical path 与 app 目录约束。
- 将关键媒体采集/替换路径收敛到事务中，确保“事务成功后再删文件”。

### Phase D（Phase 5）：完整导出链路

- 编辑页顶部工具栏新增“导出笔记”动作。
- 新增 `MarkdownNoteExportBundle`：
  - 扫描正文中实际图片引用 token；
  - 解析并筛选 app 私有 `attachments` 目录下可用文件；
  - 生成 zip，打包 `<title>.md + attachments/...`；
  - 对 legacy `minddump-media://` 导出时转换为 Obsidian `![[attachments/...]]`。
- 导出结果通过 `FileProvider` + 系统分享面板交付。

## 3. 关键改动文件

- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/MarkdownMediaAdapter.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/MarkdownNoteExportBundle.kt`
- `app/src/main/java/com/example/minddump/feature/share/data/AttachmentLocalStore.kt`
- `app/src/main/java/com/example/minddump/feature/share/data/SharedMediaImporter.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/data/CapsuleRepository.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/data/local/CapsuleMediaItemDao.kt`
- `app/src/main/java/com/example/minddump/feature/capsule/data/local/FlashCapsuleDao.kt`
- `app/src/main/res/xml/file_paths.xml`
- `app/src/main/res/values/strings.xml`

## 4. 验证记录（本机 Java）

使用本机 Homebrew JDK 17：

- `JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ./gradlew :app:compileDebugKotlin` 通过
- `JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ./gradlew :app:testDebugUnitTest --tests com.example.minddump.feature.flashnote.ui.MarkdownMediaAdapterTest` 通过
- `JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ./gradlew :app:testDebugUnitTest` 通过

## 5. KISS / Unix 约束落实

- 不引入新富文本内核，不新增复杂中间层。
- 以“小而可验证”的函数扩展现有仓储与 UI，而不是重写模块。
- 回收逻辑聚焦“本地附件 + 无引用删除”单一职责，避免提前实现复杂生命周期状态机。
- 导出实现保持“单文件打包器 + 单入口调用”，不引入额外导出子系统或任务框架。
