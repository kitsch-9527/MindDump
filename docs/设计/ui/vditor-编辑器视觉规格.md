# Vditor 编辑器视觉规格（MindDump 视觉体系）

| 字段 | 值 |
|------|-----|
| 日期 | 2026-11-13 |
| 适用对象 | anzhuo `app/src/web/src/components/SiyuanEditor.svelte`（β 团队换装中，vditor ^4.0.1，离线 dist 本地加载） |
| 上位基线 | 15 号（视觉组件开发指导，Token 唯一来源）、05 号（编辑器功能规格）、16 号 §3.1（展开限宽） |
| 前置依赖 | `ui-修复清单.md` **P0-3 token 层对齐**（本规格所有 `--md-*` 引用以其落定值为准） |
| 目的 | 在 β 完成换装后，用本规格做一次校准 + 验收；所有取值可直接粘贴 |

---

## 1. 总原则

1. **Vditor 只是正文编辑区的一个"内容面"**：它不是玻璃浮层、不是纸面全屏便签，属于 15 §② 材质判定表中的"内容面"——在 canvas 底上以卡片形态出现，圆角/边框/投影走卡片体系（`--md-r-paper-card`），**不接玻璃透明度滑块**。
2. **颜色零硬编码**：Vditor 官方主题（`classic`/`dark`）的取值不许直接用；全部经 CSS 变量覆盖映射到 `--md-*`（§3）。
3. **深浅双模式必须同时可读**（15 §② 演示底座规则）：浅色 = 纸面暖白底 + 墨色字；深色 = 深色纸 `#1F232A` + `#D7DBE2` 字（15 §③ 纸面 token，与玻璃/中性色同族）。
4. **正文字号走 bodyInput**：15sp，行高优先对齐纸面横线步进 28px（可选，见 §6.2）。

---

## 2. 工具栏精简集（对照 05 号）

05 §2 现状按钮：`← back / B bold / 📎 attach / Done`；spec 要求补 undo/redo/type 菜单；05 §6.6 要求语音追加入口。Vditor 内置工具栏 replaces 自研 `B` 按钮（消除审计 P0-1 的死按钮）。

### 2.1 定稿按钮集（`options.toolbar`）

```ts
const toolbar = [
  { name: "undo", tipPosition: "s" },          // 05 §2 spec：undo（P-E-5 交付）
  { name: "redo", tipPosition: "s" },          // 05 §2 spec：redo
  "|",
  { name: "bold", tipPosition: "s" },          // 替代自研 B 按钮（P0-1 随此消亡）
  { name: "italic", tipPosition: "s" },
  { name: "strike", tipPosition: "s" },
  "|",
  { name: "list", tipPosition: "s" },          // 与 Obsidian 端 `- ` 格式互认（05 §3）
  { name: "ordered-list", tipPosition: "s" },
  { name: "check", tipPosition: "s" },         // ORANGE 待办清单行（05 §3 双轨之一）
  "|",
  { name: "quote", tipPosition: "s" },
  { name: "code", tipPosition: "s" },
  "|",
  {
    // 附件（05 §2 AttachmentTray 的添加入口之一；实际 picker 由 Editor 的 handleAttach 承担）
    name: "attach-md",
    icon: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M16 6v8a4 4 0 0 1-8 0V7a2.5 2.5 0 0 1 5 0v7a1 1 0 0 1-2 0V8H9.5v6a2.5 2.5 0 0 0 5 0V7a4 4 0 0 0-8 0v7a5.5 5.5 0 0 0 11 0V6H16z"/></svg>',
    tip: "添加图片附件",
    tipPosition: "s",
    click: () => editorHost.dispatchAttach(),   // 转发 Native.pickMedia()（05 §4 α2 通道）
  },
  {
    // 05 §6.6 语音追加入口——占位（disabled 态，VoiceSessionManager 接入后启用）
    name: "voice-append",
    icon: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 14a3 3 0 0 0 3-3V6a3 3 0 0 0-6 0v5a3 3 0 0 0 3 3zm5-3a5 5 0 0 1-10 0H5a7 7 0 0 0 6 6.92V21h2v-3.08A7 7 0 0 0 19 11h-2z"/></svg>',
    tip: "追加语音转写（开发中）",
    tipPosition: "s",
    // click 暂缺；用 CSS .vditor-toolbar [data-type="voice-append"] 呈现禁用态
  },
];
```

**显式排除**（MindDump 是轻记录编辑器，不属于 05 号能力面）：headings/H1-H6 下拉、table、link、insert-before/after、outdent/indent、export/preview 分屏、fullscreen、edit-mode 切换。理由：05 §3 序列化仅支持 P/UL/OL/Bold 块级与行内加粗，扩展语法进 Vditor 后保存链路（normalizeMarkdownForSave）不认，会出现"看得见存不回"。

**模式**：`options.mode = "ir"`（即时渲染）。理由：`wysiwyg` 在 Android WebView 长按选择/IME 组合态不稳定；`sv` 分屏在 640dp 限宽内没有空间。`ir` 输出即 Markdown，与 05 §3 序列化契约（`getValue()` 直存）天然一致。

**其它 options 约定**：

```ts
{
  mode: "ir",
  theme: "classic",            // 深色切换走 setTheme + CSS 变量（§4），不用内置 dark 主题配色
  lang: "zh_CN",
  placeholder: "现在想到什么？",   // P1-14 文案
  value: initialMarkdown,
  cache: { enable: false },     // 离线 file:// 下 localStorage 不可靠，缓存交给 store 层
  preview: { mode: "editor" },  // 不渲染独立预览窗
  toolbarConfig: { pin: true }, // 工具栏吸顶
  counter: { enable: false },
  height: "auto",               // 高度交由外层 .editor-body 滚动，编辑器自身不内滚
}
```

### 2.2 工具栏样式

- 高度 44px（含边框），按钮命中 ≥44×44（15 §① `--md-touch-min`；Vditor 默认 36px 图标钮需补 padding，见 §3 CSS）；
- 图标色 `--md-fg2`，hover/active `--md-accent`；
- 工具栏与内容区之间用 1px `--md-divider` 分隔（浅色 `#E4DDD2` 保持现 token）；
- 语音追加禁用态：`opacity: .4; pointer-events: none;` 保留 44dp 命中区（P1-12 同规则）。

---

## 3. 主题映射：--vditor-* → --md-*（可直接粘贴）

Vditor 全部观感经 CSS 变量暴露（`.vditor` 作用域）。在 `capsule-types.css` 或独立 `vditor-theme.css` 追加：

```css
/* ═══ Vditor × MindDump 主题（浅色） ═══ */
.vditor {
  --vditor-font-family: -apple-system, "PingFang SC", "Noto Sans SC", Roboto, sans-serif;
  /* 容器 = 卡片体系（15 §① rPaperCard） */
  --vditor-border-color: var(--md-divider);
  --vditor-border-radius: var(--md-r-paper-card);          /* 12px */
  --vditor-panel-background-color: var(--md-paper);        /* 纸面暖白 #F5F3EE */
  --vditor-panel-color: var(--md-ink);                     /* 墨色 #33363C */
  /* 工具栏 */
  --vditor-toolbar-background-color: transparent;
  --vditor-toolbar-icon-color: var(--md-fg2);
  --vditor-toolbar-icon-hover-color: var(--md-accent);
  --vditor-toolbar-height: 44px;
  /* 编辑区 */
  --vditor-textarea-background-color: transparent;
  --vditor-textarea-color: var(--md-ink);
  --vditor-textarea-text-shadow-color: transparent;         /* 去掉默认文字阴影 */
  --vditor-content-color: var(--md-ink);
  --vditor-heading-border-color: var(--md-divider);
  --vditor-counter-color: var(--md-fg3);
  /* 代码/引用/表格（内容面再提亮一档：15 §② 内容面规则） */
  --vditor-code-block-background-color: rgba(0, 0, 0, 0.05);
  --vditor-code-color: var(--md-ink);
  --vditor-table-thead-background-color: rgba(0, 0, 0, 0.045);
  --vditor-blockquote-color: var(--md-fg2);
  --vditor-ir-bi-color: var(--md-accent);                   /* 加粗/斜体标记色 */
  --vditor-ir-heading-color: var(--md-ink);
  --vditor-ir-title-color: var(--md-ink);
  --vditor-ir-marker-color: var(--md-fg3);                  /* ir 模式 Markdown 标记符 */
  --vditor-panel-border-color: transparent;
  --vditor-resize-handle-color: var(--md-divider);
  /* 光标与选区 */
  --vditor-caret-color: var(--md-accent);
  --vditor-selection-color: rgba(10, 132, 255, 0.18);       /* accent 18% */
  /* 弹层（链接/emoji 面板等，虽排除入口但 ir 快捷键仍可能唤起） */
  --vditor-panel-shadow: var(--md-shadow-float);
}

/* ═══ 深色（15 §③ 深色纸 #1F232A / ink #D7DBE2） ═══ */
@media (prefers-color-scheme: dark) {
  .vditor {
    --vditor-border-color: var(--md-glass-stroke);
    --vditor-panel-background-color: var(--md-paper);       /* 深色模式下 --md-paper 已切 #1F232A */
    --vditor-panel-color: var(--md-ink);                    /* #D7DBE2 */
    --vditor-toolbar-icon-color: var(--md-fg2);
    --vditor-code-block-background-color: rgba(255, 255, 255, 0.06);
    --vditor-table-thead-background-color: rgba(255, 255, 255, 0.05);
    --vditor-selection-color: rgba(10, 132, 255, 0.32);
    --vditor-textarea-text-shadow-color: transparent;
  }
}

/* 手动主题（Settings 三选项时由 [data-theme="dark"] 触发，与媒体查询并存） */
[data-theme="dark"] .vditor { /* 同深色块内容 */ }

/* ═══ 结构微调（工具栏命中区 / 内容排版） ═══ */
.vditor-toolbar {
  padding: 0 4px;
  border-bottom: 1px solid var(--md-divider) !important;
}
.vditor-toolbar__item { min-width: var(--md-touch-min); min-height: var(--md-touch-min); }
.vditor-toolbar__item button { min-width: var(--md-touch-min); min-height: var(--md-touch-min); }
.vditor-toolbar__item button.vditor-toolbar__item--disabled,
.vditor [data-type="voice-append"] { opacity: 0.4; }
.vditor-reset {                                          /* ir 编辑区 */
  padding: 16px !important;                               /* 15 §① 间距档 */
  font-size: 15px;                                        /* bodyInput */
  line-height: 1.6;
  color: var(--md-ink);
}
.vditor-reset--ir .vditor-ir__node--expand .vditor-ir__marker { color: var(--md-fg3); }
```

> 变量名以 vditor 4.0.x `dist/index.css` 实际声明为准；若个别变量（如 `--vditor-ir-bi-color`）在 4.0.1 未暴露，用后手选择器覆盖：`.vditor-reset strong { color: var(--md-ink); font-weight: 600; }`（基线 strong 600，对齐 RichMarkdownField.svelte:230-232 的既有观感）。

---

## 4. 深色模式切换机制

1. **跟随系统**（默认）：P0-3 的 `@media (prefers-color-scheme: dark)` 驱动 `--md-*`；`.vditor` 变量块内引用 `var(--md-paper)` 等间接切换，**不**调用 `vditor.setTheme("dark", …)`（内置 dark 主题会引入非基线配色，只允许切 `"classic"` 一档）。
2. **手动覆盖**（Settings 主题三选项，P1-1）：`data-theme="light|dark"` 挂在 `<html>` 上，深色分支同时写在媒体查询与 `[data-theme="dark"]` 选择器；切换时同步调用 `vditor.setTheme("classic", "dark", "nokwys")`？——**不需要**，`setTheme` 的第二参仅影响内置类名，我们的变量覆盖已接管观感；只需保证 `.vditor--dark` 未被添加时预览区类名无副作用（`preview.theme` 固定 `"classic"`）。
3. **验收**：系统深色直启 → 编辑器深色纸底、工具栏图标 fg2 可读；浅色模式下同样校验；玻璃滑块拖动不影响编辑器（纸面不接滑块，15 §② 材质判定表）。

---

## 5. 容器与卡片体系

| 项 | 值 | 基线 |
|----|-----|------|
| 容器圆角 | `var(--md-r-paper-card)` = 12px | 15 §① rPaperCard |
| 容器边框 | `1px solid var(--md-divider)`（浅）/ `var(--md-glass-stroke)`（深） | 04 §2 / 15 §① |
| 容器背景 | `var(--md-paper)` 纸面暖白/深色纸 | 15 §③ |
| 投影 | 无（编辑器是画布上的内容卡，不是浮层）；若视觉需要弱投影 `0 1px 3px rgba(80,60,20,.1)`（浅） | 15 §4.6 纸卡投影 |
| 外边距 | `12px 16px`（与 QuickInputBar 一致的 8pt 档） | 15 §① space |
| 限宽 | 外层 `.editor-body` 内 `max-width: 640px; margin: 0 auto`（P1-15 包裹层，16 §3.1） | 16 §3.1 |

---

## 6. 排版（字阶/行高）

### 6.1 字号（15 §① 字阶）
- 正文 `bodyInput` 15px / 行高 1.6（24px）——延续 RichMarkdownField.svelte:206-208 的既有值，Vditor 端经 `.vditor-reset` 覆盖；
- ir 模式标记符（`**`、`-` 等灰色符号）`micro` 语义：`--vditor-ir-marker-color: var(--md-fg3)`；
- 工具栏 tip 文字 12px（micro 档）。

### 6.2 纸面横线（可选增强，默认不做）
15 §③ ruledStep 28dp 适用于**全屏便签载体**（13 号交互二，原生 PaperNote）；SPA 编辑器不是该载体。若产品日后要求"纸感"，用 28px 整倍行高 + repeating-linear-gradient 实现，**勿**引入暖棕横线色 `rgba(0,0,0,.075)` 以外的自造色。

---

## 7. 行为契约（与 05 号对齐，β 已实现项标注）

| 契约 | 规定 | β 现状（SiyuanEditor.svelte 头注释/代码） |
|------|------|------|
| 初始渲染 | `initialMarkdown` 一次性写入 | ✅ `onMount` 回填 |
| 外部更新受控 | store 变化（voiceFinal/dataChanged）→ 回填 + 光标保持（05 §6.2） | ⚠️ 已做 pendingValue 暂存回填，**光标保持未见**——VoiceSession 追加时会丢光标，列为换装遗留 P1 |
| change 防抖 | 编辑器层 300ms → store；store 层 debounce 2s 快照保存（05 §4） | ✅ 300ms 已实现（CHANGE_DEBOUNCE_MS） |
| flush-on-leave | 路由离开立即派发（05 §6.3） | ✅ `flush()` 已实现，Editor 路由回调已接 |
| 保存快照对比 | JSON 快照与上次不同才 saveCapsule | ✅（editorStore 层） |
| 只保存认识的结构 | 仅 P/UL/OL/Bold（05 §3）→ 工具栏排除扩展语法（§2.1 显式排除） | 工具栏配置按本规格 §2.1 校准 |

---

## 8. 移动端 / 折叠屏注意

1. **IME 避让**：编辑器高度 `auto`、不内滚（§2.1 options），滚动权交给 `.editor-body`；`heightFix.ts` 的 resize 监听已兜底 WebView 高度 bug——Vditor 初始化后**不要**再让它在 resize 时自算高度（`height: "auto"` + CSS 覆盖 `.vditor { height: auto !important; }` 防其内联高度锁死）。
2. **选区操作**：ir 模式下长按选择出原生菜单即可；禁用 Vditor 自带右键面板（`options.menu` 不配置）减少 WebView 手势冲突。
3. **16 §4.2 P4 悬停**（后续立项）：键盘模式上屏 = 输入框锚定铰链上沿，本组件无需内部改动，由外层布局分支处理；工具栏吸顶（pin:true）在 P4 上屏滚动时保持可达。
4. **640dp 限宽**：展开态（P2/P3）由 P1-15 的包裹层统一处理，Vditor 容器不要自带 max-width，避免双层限宽错位。

---

## 9. 验收清单（β 换装完成后逐项勾验）

- [ ] 工具栏 = undo/redo | B/I/S | 列表×3 | 引用/代码 | 附件/语音占位，无其它按钮；`B` 内置键可用（P0-1 消亡）
- [ ] 语音追加按钮呈禁用态（40% 透明、命中区 44dp、tip "开发中"）
- [ ] 浅色：纸面暖白底 `#F5F3EE`、墨色字、光标/选区 accent 蓝；无任何 Vditor 默认灰蓝残色
- [ ] 深色（系统切换 + Settings 手动两种路径）：`#1F232A` 底 `#D7DBE2` 字，工具栏图标可读
- [ ] 容器圆角 12px、边框 1px `--md-divider`，与 TodoSection/AttachmentTray 卡片同框观感一致
- [ ] 正文 15px，拖玻璃滑块（P1-10）编辑器**不**变透明（纸面不接滑块）
- [ ] 限宽 640dp 居中（720px+ 窗口验证）
- [ ] 加粗文字保存后重进，`**…**` 保真（05 §3 契约）
- [ ] 编辑中直接返回 Home，内容不丢（flush-on-leave）
