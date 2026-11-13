# UI 修复清单 · P0/P1/P2

| 字段 | 值 |
|------|-----|
| 日期 | 2026-11-13 |
| 依据 | `ui-审计报告.md`（判定编号 T-*/S-*/H-*/E-*/C-*/ST-*/TR-*/CC-*/CL-*/CP-*/SB-*/TD-*/ET-*/AT-*/RM-*/QI-*） |
| 执行窗口 | **P0/P1 全部推迟到 β 团队完成 `app/src/web` 移植后执行**（避免同文件冲突）；批次 0 为原生侧，β 期间即可做 |
| 约束 | 不改 `core`/`service`；web 侧改动集中在 `app/src/web/src/styles/capsule-types.css`、`index.html` 与各 `.svelte` |
| 对应报告尾部 | 批次顺序见 `ui-审计报告.md` §7 |

优先级口径：
- **P0** 影响可用性，迁移完成前必须修；
- **P1** 视觉基线偏离（15/13 号明文条款被违反）；
- **P2** 增强（16 号自列"后续立项"项、动效补齐、文案统一等）。

---

## P0（迁移完成前必须修，3 项 + 1 关联项）

### P0-1 EditorToolbar Bold 死按钮接线（对应 E-4/ET-2）

- **位置**：`app/src/web/src/routes/Editor.svelte:100-105`、`app/src/web/src/components/EditorToolbar.svelte:13`
- **现状**：Toolbar `dispatch("bold")`，Editor 模板只监听 `on:back / on:attach / on:done`，Bold 点击无任何效果。
- **改法**（β 后组件是 `SiyuanEditor`，二选一按其最终 API 定）：
  1. Vditor 方案（推荐）：Editor 不再自接，直接在 Vditor `toolbar` 配置里保留内置 `bold` 键（见 `vditor-编辑器视觉规格.md` §2），并**删除** EditorToolbar 里的 `B` 按钮，避免双入口；
  2. 若保留自研工具栏：Editor 模板补 `on:bold={handleBold}`，`handleBold` 调 `editorRef.setEditorMarkdown()` 或 Vditor 实例 `vditor.insertValue('**', '**')`/`updateValue()`。
- **验收**：点击 Bold，选区文字变粗并触发 change → 自动保存。

### P0-2 index.html viewport 修正（对应 S-1/S-2）

- **位置**：`app/src/web/index.html:5`
- **现状**：`maximum-scale=1.0, user-scalable=no`（WCAG 1.4.4 违规，低视力用户无法放大）；且无 `viewport-fit=cover`，全站 `env(safe-area-inset-*)` 恒 0。宿主 targetSdk=36，Android 15+ 强制 edge-to-edge 后顶栏/底部将压入系统栏。
- **建议**：
  ```html
  <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
  ```
  保留缩放能力；WebView 手势缩放如需禁用（避免与原生冲突），改由 `MainActivity` 的 `WebView.settings.setSupportZoom(false)` 层面处理，不要在 meta 上禁用户缩放。

### P0-3 Token 层一次性对齐基线（对应 T-1~T-7/T-11/T-9，YELLOW 紫色为语义错误）

- **位置**：`app/src/web/src/styles/capsule-types.css:1-41`
- **改法**：整块替换 `:root` 取值（浅色列按 15 §①，深色列进 `@media (prefers-color-scheme: dark)`，与 P1-1 同一提交落地）：

  ```css
  :root {
    /* ── 五色语义（15 §① 唯一来源）── */
    --md-red:    #E5484D;  /* 重要（原 #FF5C5C） */
    --md-orange: #FF9F0A;  /* 待办（原 #FF9A3C） */
    --md-yellow: #FFD60A;  /* 灵感（原 #9D7CF7 紫色，语义错误，必改） */
    --md-green:  #30D158;  /* 会议（原 #52C49A） */
    --md-blue:   #0A84FF;  /* 笔记（原 #4A8CFF） */
    /* ── 中性/材质 ── */
    --md-canvas: #F2F3F5;               /* 原 #FDFBF7 */
    --md-paper: #F5F3EE;                /* 纸面暖白（15 §③） */
    --md-ink: #33363C;                  /* 纸面墨色 */
    --md-fg: #1C1C1E; --md-fg2: #555555; --md-fg3: #8A8A8E;
    /* 玻璃（15 §②）：α 接全局滑块，桥字段见批次 0 */
    --md-glass-tint-rgb: 250, 250, 252;
    --md-glass-alpha: 0.78;             /* 0.30–1.00，Settings 滑块写入 */
    --md-glass-stroke: rgba(0, 0, 0, 0.10);
    --md-glass-blur: blur(18px) saturate(1.4);
    --md-shadow-float: 0 14px 44px rgba(0, 0, 0, 0.45);
    /* ── 圆角（15 §①）── */
    --md-r-bubble: 26px; --md-r-sheet: 22px;
    --md-r-card: 16px;   --md-r-paper-card: 12px; --md-r-pill: 999px;
    /* 保留：--md-touch-min / --md-duration-* / --md-ease-* 不动 */
  }
  @media (prefers-color-scheme: dark) {
    :root {
      --md-canvas: #0B0D10;
      --md-paper: #1F232A; --md-ink: #D7DBE2;
      --md-fg: #E9EBEE; --md-fg2: #9AA0AB; --md-fg3: #6B7280;
      --md-glass-tint-rgb: 19, 21, 27;
      --md-glass-stroke: rgba(255, 255, 255, 0.13);
    }
  }
  ```

- **兼容策略**：旧 token 名（`--md-primary/--md-secondary/--md-meta-muted/--md-top-bar-*`）先**别名过渡**而非删除，避免一次改 16 个文件：
  ```css
  --md-primary: var(--md-fg);
  --md-secondary: var(--md-fg2);
  --md-meta-muted: var(--md-fg3);
  --md-top-bar-bg: var(--md-canvas);      /* P1-8 正式改组件后可删 */
  --md-top-bar-fg: var(--md-fg);
  --md-accent: var(--md-blue);            /* accent 归位基线蓝（P1-9） */
  ```
  五色与黄色修正会立即改善 CapsuleCard 色条、TypePicker、TodoSection 橙勾（无需改组件文件）。
- **验收**：黄色 chip 显示为 `#FFD60A`；全站无 `#9D7CF7` 残留；`grep -rn "9D7CF7\|FF5C5C\|4A8CFF" app/src/web/src` 为空。

### P0-4 Editor/Capture 内容区底部 safe-area（对应 E-8/C-5，与 P0-2 同批）

- **位置**：`app/src/web/src/routes/Editor.svelte:147`、`Capture.svelte:64`
- **改法**：
  ```css
  .editor-body { padding-bottom: max(12px, env(safe-area-inset-bottom)); }
  .capture-body { padding-bottom: max(12px, env(safe-area-inset-bottom)); }
  ```
  Settings/Trash/Home 已有顶部写法，底部仅 Home FAB 处理过，其余页面正文同批补齐（Settings.svelte:234、Trash.svelte:128 的 `.body`）。

---

## P1（视觉基线偏离，14 项）

### P1-1 深色模式全量落地（对应 T-8）

- **位置**：`capsule-types.css`（token 层已由 P0-3 引入）+ 各组件残留硬编码色。
- **改法**：
  1. P0-3 的 `@media (prefers-color-scheme: dark)` 块为基准；
  2. 清理组件内硬编码：`rgba(255,255,255,0.12)`（Home.svelte:114、EditorToolbar.svelte:43）→ `color-mix(in srgb, var(--md-fg) 12%, transparent)` 或定义 `--md-pressed: rgba(255,255,255,.12)`/深色 `rgba(0,0,0,.08)`；`#b3261e` 三处（Editor.svelte:153、Settings.svelte:279、Trash.svelte:159）→ 统一 `--md-error: #E5484D`（深浅同值，基线 red 即错误色）；
  3. Settings「通用」组补主题三选项（跟随系统/浅色/深色），实现为 `data-theme` 属性覆盖 + `matchMedia('(prefers-color-scheme: dark)')` 监听，字段挂 `AppSettingsJson.theme`（桥改动归批次 0）。

### P1-2 玻璃材质 token + QuickInputBar 玻璃化（对应 T-9/QI-1）

- **位置**：`capsule-types.css`（P0-3 已备 token）、`components/QuickInputBar.svelte:38-47`
- **改法**：QuickInputBar 作为 SPA 内"输入泡"语义载体，对齐 15 §②/13 §ix1 玻璃配方：

  ```css
  .quick-input {
    background: rgba(var(--md-glass-tint-rgb), var(--md-glass-alpha));
    -webkit-backdrop-filter: var(--md-glass-blur);
    backdrop-filter: var(--md-glass-blur);
    border: 1px solid var(--md-glass-stroke);
    box-shadow: var(--md-shadow-float);
    border-radius: var(--md-r-bubble);   /* 26dp 泡 */
    color: var(--md-fg);
  }
  .submit-btn { background: var(--md-accent); }
  ```
  注意：玻璃面内文字恒 100%（勿给 input/placeholder 降透明度）；`--md-glass-alpha` 滑块联动见 P1-10。

### P1-3 CapsuleTypePicker 改 FilterChip 语义（对应 CP-1/CP-2/CP-3/CP-5/CP-6/CP-7）

- **位置**：`components/CapsuleTypePicker.svelte:8-46`、`capsule-types.css:43-48`
- **现状**：英文色名上屏 + 整块类型色填充 + 28px 触控。
- **改法**：
  1. 映射表加中文语义名与色点（15 §4.4：色名不进 UI 文案）：
     ```svelte
     const TYPES = [
       { key: "ALL", label: "全部" }, { key: "RED", label: "重要" },
       { key: "ORANGE", label: "待办" }, { key: "YELLOW", label: "灵感" },
       { key: "GREEN", label: "会议" }, { key: "BLUE", label: "笔记" },
     ];
     ```
  2. 样式改中性底 + 色点 + 选中 accent 描边（Home 过滤条场景）：
     ```css
     .type-chip {
       display: inline-flex; align-items: center; gap: 5px;
       min-height: var(--md-touch-min);          /* ≥44dp */
       padding: 8px 14px; border-radius: var(--md-r-pill);
       background: transparent; border: 1px solid var(--md-glass-stroke);
       color: var(--md-fg2); font-size: 13px;
     }
     .type-chip .dot { width: 7px; height: 7px; border-radius: 99px; }
     .type-chip.active { border-color: var(--md-accent); color: var(--md-accent); }
     .type-chip:not(.active) { opacity: 1; }   /* 去掉 .5 全局降透明（CP-6） */
     ```
     Editor 内 `compact` 模式可保留 TypeChip 圆形语义（24/34dp 圆 + 类型色 15% 底 + 选中描边），但同样用中文 label + `aria-pressed`。
  3. 每个 chip 加 `aria-pressed={selected === t}`，容器加 `role="group" aria-label="类型筛选"`。
  4. `md-chip-*` 实底类仅保留给 CapsuleCard 类型徽标使用（徽标允许类型色，见 CC-4）。

### P1-4 emoji 图标 → 内联 SVG（对应 H-3/CC-6/ET-5/AT-2/H-9）

- **位置**：Home.svelte:73-74,82 / CapsuleCard.svelte:36 / EditorToolbar.svelte:14 / AttachmentTray.svelte:16-18
- **改法**：新建 `components/icons.ts` 导出 path 常量（15 §⑤ 已给全部 path），统一 `<svg viewBox="0 0 24 24" fill="currentColor">` 渲染，尺寸 16/20/24 三档。需要替换：trash、settings(齿轮，15 号未给 path，用 Material Symbols outlined `settings` path)、mic、paperclip（Material `attach_file`）、keyboard。FAB `+` 改 `add` path。示例：

  ```ts
  export const PATHS = {
    trash: "M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
    mic: "M12 14a3 3 0 0 0 3-3V6a3 3 0 0 0-6 0v5a3 3 0 0 0 3 3zm5-3a5 5 0 0 1-10 0H5a7 7 0 0 0 6 6.92V21h2v-3.08A7 7 0 0 0 19 11h-2z",
    add: "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    attach: "M16 6v8a4 4 0 0 1-8 0V7a2.5 2.5 0 0 1 5 0v7a1 1 0 0 1-2 0V8h-1.5v6a2.5 2.5 0 0 0 5 0V7a4 4 0 0 0-8 0v7a5.5 5.5 0 0 0 11 0V6H16z",
  } as const;
  ```
  CapsuleCard 语音标记同时升级为迷你波形 mwave（见 P2-6，可先换 mic 图标）。

### P1-5 触控目标统一 ≥44dp（对应 H-4/C-4/ST-5/TR-3/CP-3/TD-3/AT-4/QI-2/ET-6）

- **改法**（一条通用规则 + 逐点补丁）：
  1. 通用：所有 icon/text 小按钮统一 `min-width: var(--md-touch-min); min-height: var(--md-touch-min);`（照抄 EditorToolbar.svelte:37-38 的正确写法），视觉尺寸不变、命中区放大（必要时 `background-clip` 或透明 padding）：
     - Home.svelte:105-113 `.icon-btn`（padding 4/8 → min 44×44）
     - Capture.svelte:56-62 / Settings.svelte:226-232 / Trash.svelte:119-125 `.back-btn`
     - TodoSection.svelte:80-87 `.todo-delete`（padding 0 4 → min 44×44，负 margin 收视觉）
     - AttachmentTray.svelte:49-64 `.thumb-remove`（20×20 → 24px 视觉 + 44px 命中：外层 wrapper 加 `padding:10px`，按钮绝对定位内缩）
     - QuickInputBar.svelte:57-66 `.submit-btn`（36×36 → 44×44，泡内仍协调）
     - Trash.svelte:150-158 `.action-btn`（min-height 44）
     - EditorToolbar.svelte:44-50 `.tb-btn.primary` 补 `min-height: var(--md-touch-min)`
  2. TypePicker 已并入 P1-3；TodoSection checkbox 外层 `<label>` 包裹 44dp 行高（TD-3）。

### P1-6 CapsuleCard previewText 正则修复（对应 CC-2）

- **位置**：`components/CapsuleCard.svelte:17`
- **现状**：`content.replace(/[*#\-\d.]/g, "")` 把**数字与句点**全删（"下午3点开会"→"下午点开会"）。
- **改法**：只剥 Markdown 标记，不动正文数字：
  ```ts
  function previewText(content: string): string {
    return content
      .replace(/^#{1,6}\s+/gm, "")      // 标题前缀
      .replace(/[*_`~]{1,3}/g, "")      // 行内标记
      .replace(/\[(.*?)\]\(.*?\)/g, "$1") // 链接留文本
      .replace(/^\s*[-*+]\s+/gm, "")    // 列表前缀
      .trim().slice(0, 120);
  }
  ```
- **验收**："下午 3 点开会" 预览保留 "3"。

### P1-7 圆角全量 token 化（对应 CC-8/CP-5/TD-7/ET-8/AT-6/TR-5/ST-5/SB-2/RM-3）

- **改法**：P0-3 落 token 后，按组件替换裸值：
  | 位置 | 现值 | 改为 |
  |------|------|------|
  | CapsuleCard.svelte:60 | `0 8px 8px 0` | `0 var(--md-r-card) var(--md-r-card) 0` |
  | CapsuleTypePicker.svelte:39 | `20px` | `var(--md-r-pill)` |
  | SearchBar.svelte:24 | `12px` | `var(--md-r-paper-card)` |
  | TodoSection.svelte:97 | `8px` | `var(--md-r-paper-card)` |
  | EditorToolbar.svelte:36,49 | `8px` | `var(--md-r-pill)`（按钮 pill 化，同 15 §4.8） |
  | AttachmentTray.svelte:38,68 | `8px` | `var(--md-r-paper-card)` |
  | Trash.svelte:143 | `8px` | `var(--md-r-paper-card)` |
  | Settings.svelte:238,264 | `12px`/`8px` | `var(--md-r-paper-card)` / `var(--md-r-pill)` |
  | QuickInputBar.svelte:46 | `16px` | `var(--md-r-bubble)`（并入 P1-2） |

### P1-8 顶栏去棕色，归位中性体系（对应 H-5）

- **位置**：Home.svelte:98 / Capture.svelte:53 / Settings.svelte:221 / Trash.svelte:114 / EditorToolbar.svelte:26（引用 `--md-top-bar-bg`）
- **改法**：P0-3 已把 `--md-top-bar-bg` 别名到 `--md-canvas`。正式修：各 top-bar 改 `background: var(--md-canvas); color: var(--md-fg); border-bottom: 1px solid var(--md-glass-stroke);`，删除四个组件对旧 token 的引用，随后从 css 中删除 `--md-top-bar-*` 定义。icon-btn 按压态改 `--md-pressed`（见 P1-1）。

### P1-9 accent 统一（对应 ET-6/T-6）

- **改法**：P0-3 后 `--md-accent = var(--md-blue) = #0A84FF` 自动生效：FAB（Home.svelte:128）、voice-btn（Settings.svelte:265）、submit-btn（QuickInputBar.svelte:58）、保存钮（EditorToolbar.svelte:45 现在硬用 `--md-blue`，改 `var(--md-accent)` 保持语义）。完成后 `grep -n "md-top-bar-fg" 应用在 accent 钮上的四处` 清理。

### P1-10 Settings 补玻璃透明度滑块 + 默认类型（对应 ST-1/ST-2/C-2）

- **位置**：`routes/Settings.svelte`「通用/外观」组；桥字段 `AppSettingsJson`（native.ts:401-410，主仓；anzhuo 侧对应 bridge）
- **前置**：批次 0 原生侧先加 `glassAlpha: number`（0.30–1.00，默认 0.78）与 `defaultCapsuleType` 字段。
- **改法**：
  ```svelte
  <label class="row">
    <span class="row-label">玻璃透明度</span>
    <span class="row-value">{Math.round(settings.glassAlpha * 100)}%</span>
  </label>
  <input type="range" min="0.30" max="1.00" step="0.01"
    aria-label="玻璃透明度"
    value={settings.glassAlpha}
    on:input={(e) => {
      document.documentElement.style.setProperty("--md-glass-alpha", e.currentTarget.value);
    }}
    on:change={(e) => patch("glassAlpha", Number(e.currentTarget.value))} />
  ```
  启动时（main.ts 握手后）读 settings 写入 `--md-glass-alpha`；「默认类型」下拉写 `defaultCapsuleType`，Capture.svelte:11 初始化改为读该设置（修 C-2"默认沿用上次/默认类型"）。

### P1-11 Trash 彻底删除二次确认 + 触控（对应 TR-2/TR-3）

- **位置**：`routes/Trash.svelte:91,150-158`
- **改法**：
  ```svelte
  {#if confirmId === item.id}
    <span class="confirm-hint">彻底删除不可恢复？</span>
    <button class="action-btn danger" on:click={() => purge(item.id)}>确认删除</button>
    <button class="action-btn" on:click={() => confirmId = null}>取消</button>
  {:else}
    <button class="action-btn danger" on:click={() => confirmId = item.id}>彻底删除</button>
  {/if}
  ```
  （`let confirmId: string | null = null`；行内两步确认优于 `confirm()` 弹窗，且不阻塞 WebView。）按钮 min-height 44 并入 P1-5。

### P1-12 编辑器语音追加入口占位（对应 E-3/ET-4）

- **位置**：`components/EditorToolbar.svelte:12-16`
- **改法**：在 attach 左侧加禁用态占位按钮（05 §6.6）：
  ```svelte
  <button class="tb-btn" disabled aria-label="追加语音转写" title="语音追加（开发中）">
    <svg …mic path…/>
  </button>
  ```
  β 的 Vditor 方案则放进 toolbar 自定义键（见规格文档 §2）。禁用态 `opacity .4` 但保持 44dp 命中，避免"看起来能点"。

### P1-13 TodoSection 拖拽排序移动端替代（对应 TD-2/TD-6）

- **位置**：`components/TodoSection.svelte:28-43`
- **现状**：HTML5 `draggable` 在 Android WebView 触屏不触发，排序不可用；`(idx)` 作 key 有复用错位风险。
- **改法**：
  1. 每行加 ↑/↓ 两个 44dp 图标钮（`on:click={() => dispatch("reorder", {from: idx, to: idx-1/-1 时禁用})}`），功能等价、实现确定；
  2. key 改用稳定 id：`{#each items as item, idx (item.id ?? idx)}`（桥补 id 归批次 0；没有 id 前至少保序渲染）；
  3. 长按拖拽（touch 事件 + translateY）列为 P2 增强，不阻塞。

### P1-14 文案统一中文（对应 E-9/CL-5/TR-6/TD-5/QI-5/SB/S-3）

- **清单**（保留 04 号原文英文空态的选项见下）：
  | 位置 | 现文案 | 改为 |
  |------|--------|------|
  | Editor.svelte:108,110 | Loading... / Capsule not found. | 加载中… / 未找到该胶囊 |
  | EditorToolbar.svelte:11,15 | Edit / Done | 编辑 / 完成 |
  | TodoSection.svelte:26,38,43 | Tasks / New task... / + Add task | 待办 / 新建待办… / ＋ 添加待办 |
  | QuickInputBar.svelte:31 | What's on your mind? | 现在想到什么？ |
  | SearchBar.svelte:13 | Search capsules... | 搜索胶囊… |
  | Settings.svelte:83,179-180 | Loading… / 开始语音测试 | 加载中…（统一） |
  | Trash.svelte:76 | Loading… | 加载中… |
  | index.html:2 | lang="en" | lang="zh-CN" |
  - CapsuleList 空态：04 号 spec 原文即英文（"No capsules yet. / Press volume key to capture."），**建议**一并中文化为「还没有胶囊。/ 按音量键开始记录。」并在 04 号补一句中文文案定稿，避免两仓漂移。
  - CapsuleList.svelte:16-17 Today/Yesterday → 今天/昨天（04 号"本地化"要求，现仅日期部分本地化）。

### P1-15 Home 限宽 640dp（16 §3.1 单栏限宽的最低成本项；四姿态其余项维持 P2）

- **位置**：Home.svelte:86-93（`.home` 内列表区）、Editor.svelte（`.editor-body`）、Capture/Settings/Trash `.body`
- **改法**：
  ```css
  .list-container > :global(*) { max-width: 640px; margin: 0 auto; }
  ```
  或在每个 route 根部加 `.page-inner { max-width: 640px; margin: 0 auto; }` 包裹层（推荐后者，TopBar 仍通栏、内容限宽，符合 16 §3.1 图示）。

---

## P2（增强，11 项）

### P2-1 四姿态完整适配（双栏/P4）
16 §7 自列"非本轮范围、后续单独立项"。前置依赖原生 `PostureBus`（16 §2）。SPA 侧预留：媒体查询 `@media (min-width: 720px)` 钩子 + Home/Editor 双栏骨架（列表 42%/≤340dp + 主栏 640dp）。**本项立新任务，不进本轮批次。**

### P2-2 动效补齐（对应 CC-9/CL-3/15 §⑥）
- 卡片进入：`.capsule-card { animation: card-in var(--md-duration-medium) var(--md-ease-decelerate) both; animation-delay: calc(var(--i, 0) * 30ms); }` + `@keyframes card-in { from { opacity: 0; transform: translateY(8px); } }`（`style="--i:{idx % 10}"` 控制 stagger 上限 300ms）；
- Capture 保存成功：泡内按钮短暂变 ✓ + 缩回 FAB 方向的 200ms 过渡（简化版"胶囊长出来"）；
- 全站包一层：
  ```css
  @media (prefers-reduced-motion: reduce) { *, *::before, *::after { animation-duration: 0.01ms !important; transition-duration: 0.01ms !important; } }
  ```

### P2-3 投影暖色化（对应 T-12）
`--md-card-shadow: 0 1px 3px rgba(80, 60, 20, 0.1)`（基线纸卡投影），深色模式改 `0 1px 3px rgba(0,0,0,.4)`；FAB 改 `var(--md-shadow-float)` 的弱化版 `0 6px 20px rgba(0,0,0,.3)`。

### P2-4 对比度微调（对应 CC-4/CP-6/T-13）
P0-3 别名后 secondary→fg2(#555)=5.7:1、meta-muted→fg3(#8A8A8E)=3.5:1 已大幅改善；fg3 仅用于 ≥14px 或非关键文字（空态 hint 提升到 fg2）。类型徽标白字问题：改 `color-mix(in srgb, white 92%, var(--md-red))` 或底色加深 10%——逐色校验 ≥4.5:1（YELLOW #FFD60A 上用 `#3A3000` 深字而非白字）。

### P2-5 Settings 语音测试波形化（对应 ST-6）
`level-bar` 换成 8 根柱的迷你 LIVE 波形（div flex + `transform: scaleY(voiceLevel * 随机抖动)`，40ms 刷新对齐 15 §4.2），或至少把 4px 条改 16px 高柱状。80ms linear → `var(--md-duration-fast) var(--md-ease-standard)`。

### P2-6 AttachmentTray AudioPill 形态（对应 AT-3）
audio 附件改 pill：`border-radius: var(--md-r-pill); background: color-mix(in srgb, var(--md-orange) 16%, transparent); border: 1px solid color-mix(in srgb, var(--md-orange) 35%, transparent);` + mic 图标 + 时长 micro 字（时长字段归批次 0 桥扩展；无时长前显示"录音"）。

### P2-7 Trash 预览去 MD + 相对时间（对应 TR-4）
复用 P1-6 的 `previewText()`（抽到 `utils/preview.ts` 共用）；`updatedAt` 距今 <24h 显示 HH:mm，否则日期。

### P2-8 杂项
- SearchBar 加 16px 搜索 leading 图标 + `aria-label="搜索胶囊"`（SB-3/SB-4）；
- CapsuleTypePicker 顺序改 ALL/RED/ORANGE/YELLOW/GREEN/BLUE（CP-4）；
- CapsuleCard 补 Space 键激活（CC-7：`e.key === " "`）；keydown 换 `on:keydown={(e) => (e.key === "Enter" || e.key === " ") && dispatch("open")}`；
- RichMarkdownField→SiyuanEditor 过渡后确认 `aria-placeholder`（RM-4）；
- Editor 「待办非橙也显示」的放宽写回 05 号文档备注（E-5）。

### P2-9 Settings 双栏（16 §7）
同 P2-1 立项，`@media (min-width: 720px)` 左导航右内容。

### P2-10 空态引导视觉（对应 CL-2）
空态加 mic SVG 大图标 + 主色描边卡片，替代两行灰字；文案见 P1-14。

### P2-11 搜索防抖确认（对应 SB-5）
确认 `capsuleStore.setSearchQuery` 内部是否真有 250ms 防抖；若无，在 SearchBar 加 `debounce(250)`，避免每键全表过滤。

---

## 附：批次执行顺序（同报告 §7，此处为可勾选版）

- [ ] **批次 0（β 期间，原生侧）**：桥 `AppSettingsJson` + `glassAlpha`/`defaultCapsuleType` 字段；edge-to-edge insets 方案确认
- [ ] **批次 1（P0）**：P0-3 token → P0-2 viewport → P0-4 底部 inset → P0-1 Bold 接线
- [ ] **批次 2（P1 核心）**：P1-1 深色 → P1-2 玻璃 → P1-3 TypePicker → P1-4 SVG 图标 → P1-5 触控
- [ ] **批次 3（P1 一致性）**：P1-7 圆角 → P1-8 顶栏 → P1-9 accent → P1-10 滑块 → P1-11 Trash → P1-12 语音占位 → P1-13 Todo → P1-6 正则 → P1-14 文案 → P1-15 限宽
- [ ] **批次 4（P2）**：按余量，P2-2/P2-4 优先
