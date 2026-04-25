# 组件显示模式统一为主页风格（Premium 实施计划）

## 1. 目标

- 仅统一视觉语言到主页暖纸面风格，不改业务行为。
- 以 `docs/home-row-sample.html` 作为主页条目样式唯一真源。
- 强调 KISS：少改动、少抽象、可验证。

## 2. 约束

- 不改 ViewModel、Repository、Domain、路由、权限、埋点。
- 不新增功能交互（置顶/收藏功能不在本次范围）。
- 仅调整 token、布局、颜色、描边、阴影、字号与间距。

## 3. 分阶段执行策略（多上下文）

### Phase 1：主页条目 1:1 对齐（Composer 2）

- 文件：`FlashNoteListScreen.kt`、`ic_home_paperclip.xml`。
- 落地 `leftGutter(34dp)`、`leftClip(132x46 右 1/3 可见)`、`2 列 3 行`结构。
- 保持标题单行省略、附件图标 28dp、时间 12sp。

### Phase 1 审计与修补（Premium）

- 修复点击遮挡、结构偏差、样式细节不一致。
- 保证“只改视觉，不改功能行为”。

### Phase 2：Token 收敛（Composer 2）

- 文件：`FlashNoteScreen.kt` 等编辑态相关页面。
- 将遗留 `MaterialTheme.colorScheme.*` 显示色替换为 `CapsuleUiColorTokens` / `HomeStyleTokens`。

### Phase 2 审计与修补（Premium）

- 审核模式信息表达、样式一致性、潜在过度设计。
- 收敛为最小必要改动。

### Phase 3：悬浮/Overlay 一致化（Composer 2）

- 文件：`FlashCapsulePrototypeDemoScreen.kt`、`CapsuleOverlayContent.kt`、`CapsuleOverlayFeedContent.kt`、`CapsuleUiTokens.kt`。
- 统一改为 token 出口调用，避免页面层直接拼色。

### Phase 3 审计（Premium）

- 核查与计划一致性、风险与回归。
- 确认无阻塞后进入交付。

## 4. 验收清单

- 主页条目结构和比例与 HTML 样例一致。
- 回形针为右 1/3 裁切露出，且不破坏行交互。
- 编辑页、悬浮页、Overlay 页色板统一为主页语义 token。
- 无 linter 新错误。

## 5. 非目标

- 不实现置顶/收藏的数据能力与排序能力。
- 不做架构重构、不新增复杂组件层。
