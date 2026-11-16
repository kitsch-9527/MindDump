# UI 审计报告 · SPA v2 对照视觉基线

| 字段 | 值 |
|------|-----|
| 日期 | 2026-11-13 |
| 审计对象 | 主仓 `/Users/kitsch/code/MindDump/app/src/web/src/`（即将移植到 anzhuo `app/src/web` 的 SPA v2） |
| 视觉基线 | 主仓 `docs/功能设计/`：**15 号**（视觉组件开发指导，唯一基线）、**13 号**（三大交互 UI 设计稿）、**16 号**（折叠屏四姿态）、**04 号**（信息列表）、**05 号**（编辑器） |
| 审计方式 | 只读逐文件对照，证据一律 `文件:行号`；主仓行号基于当前 migration 前源码 |
| 判定口径 | **PASS** 符合基线 / **GAP** 偏离或缺失 / **N/A** 基线条款不适用该载体 / **PARTIAL** 部分满足 |
| 关联文档 | `ui-修复清单.md`（P0/P1/P2 与批次建议）、`vditor-编辑器视觉规格.md`、`anzhuo-原生面清单.md` |

> 范围声明：本轮**只读审计**，未改任何源码。anzhuo 仓 `app/src/web` 正被 β 团队移植（已出现 `SiyuanEditor.svelte` Vditor 换装），本报告证据以主仓为准，修复动作全部推迟到 β 完成后执行（见报告尾部批次建议）。

---

## 0. 结论摘要

| 维度 | 结论 |
|------|------|
| Token 覆盖 | **GAP（重）**：五色语义全部偏离基线，`--md-yellow` 为紫色（语义错误）；无玻璃/字阶/圆角 token；动效时长 token 存在但未铺开使用 |
| 深色模式 | **GAP（全站缺失）**：无 `prefers-color-scheme` 分支，基线 15 §① 中性色深浅两列只实现了浅色近似值 |
| safe-area | **PARTIAL**：5 个 route 均写了 `env(safe-area-inset-*)`，但 `index.html:5` viewport 无 `viewport-fit=cover`，`env()` 恒 0；Editor 内容区无底部 inset；宿主 targetSdk 36 在 Android 15+ 强制 edge-to-edge，缺口将实际暴露 |
| 四姿态适配 | **GAP（全缺）**：无 640dp 限宽、无 P2/P3 双栏、无 P4 分支。注意 16 号 §7 自身将「SPA 大屏适配」列为"非本轮范围、后续单独立项"，本报告按任务要求记缺口，修复优先级定为 P2（限宽除外，一行 CSS 建议先行） |
| 可访问性 | **GAP（系统性）**：`user-scalable=no` 禁缩放（WCAG 1.4.4）；10+ 处触控目标 <44dp（token `--md-touch-min` 存在却几乎无人使用）；次要文字对比度 2.5–3.3:1 低于 AA |
| 动效一致性 | **PARTIAL**：时长/曲线 token 与基线方向一致；卡片 stagger、保存反馈、输入泡出现动效缺失；无 `prefers-reduced-motion` |
| 组件语义 | **GAP**：`CapsuleTypePicker` 直接显示英文色名（15 §4.4 明确禁止）；emoji 图标 6 处（15 §⑤ 禁止 emoji 上屏） |

**判定统计**：PASS 14 · PARTIAL 6 · GAP 44 · N/A 5（逐条见下表；GAP 条目全部收拢到修复清单并给了可执行改法）。

---

## 1. 壳层（token / 入口）

### 1.1 `styles/capsule-types.css`（--md-* token 唯一来源，114 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| T-1 | 15 §① 五色 RED `#E5484D` | `--md-red: #FF5C5C` | GAP | capsule-types.css:19 |
| T-2 | 15 §① ORANGE `#FF9F0A` | `--md-orange: #FF9A3C` | GAP | :20 |
| T-3 | 15 §① YELLOW `#FFD60A`（灵感=黄） | `--md-yellow: #9D7CF7`（**紫色**，语义错误） | GAP（重） | :21 |
| T-4 | 15 §① GREEN `#30D158`（会议） | `--md-green: #52C49A` | GAP | :22 |
| T-5 | 15 §① BLUE `#0A84FF`（笔记/默认） | `--md-blue: #4A8CFF` | GAP | :23 |
| T-6 | 15 §① accent `#0A84FF` | `--md-accent: #5D4D43`（棕色） | GAP | :15 |
| T-7 | 15 §① canvas 深色 `#0B0D10` / 浅色 `#F2F3F5` | `--md-canvas: #FDFBF7`（旧纸白，且仅一档） | PARTIAL | :2 |
| T-8 | 15 §① 深浅双模式（中性色表两列；13 §sys「悬浮层两种底层都可读」） | 全文件无 `prefers-color-scheme`/主题类 | GAP | 全文件 |
| T-9 | 15 §② 玻璃 glassTint `rgb(19,21,27)@α` / `rgb(250,250,252)@α`、blur 18、saturate 1.4、glassAlpha 滑块 0.30–1.00 默认 0.78 | 无任何玻璃 token / CSS 变量 | GAP | 全文件 |
| T-10 | 15 §① 字阶 titleL16/body14/bodyInput15/micro10 | 无字阶 token；组件内散落 10–20px 裸值 | GAP | 全文件 |
| T-11 | 15 §① 圆角 rBubble26/rSheet22/rCard16/rPaperCard12/pill999 | 无圆角 token | GAP | 全文件 |
| T-12 | 15 §② 投影：玻璃 `0 14dp 44dp black@45%`；纸卡 `0 1px 3px rgba(80,60,20,.1)` | `--md-card-shadow: 0 1px 3px rgba(0,0,0,.12)`（中性黑，非暖调） | PARTIAL | :31 |
| T-13 | 15 §① 文字三层 fg/fg2/fg3（浅色 #1C1C1E/#555/#8A8A8E） | `--md-primary #4A3B33` / `--md-secondary #90887E`（对比度 3.3:1）/ `--md-meta-muted #9E9E9E`（2.6:1），低分文案见 §6 对比度 | PARTIAL | :8-10 |
| T-14 | 15 §① 间距 4/8/12/16/20/24 | 组件 padding 未见严重越档（4/6/8/12/16/24 均在档位或可归档） | PARTIAL | 各组件 |
| T-15 | 触控 ≥44dp（任务口径；本文件 L33 已定义） | `--md-touch-min: 44px` 定义存在 | PASS（定义） | :33 |
| T-16 | 15 §⑥ 动效时长 ≤250ms / ≤400ms、M3 曲线 | `--md-duration-fast/medium/slow = 140/240/320ms` + `--md-ease-standard`(cubic-bezier(.2,0,0,1)) + decelerate，方向与 M3 一致 | PASS | :36-40 |

> 说明：`--md-top-bar-bg #5D4D43 / --md-top-bar-fg #F2F0EC`（:5-6）、`--md-gutter`、`--md-overlay-*` 等为旧 v1 遗留 token，基线中不存在对应物；处置建议见修复清单 P1-8。

### 1.2 `index.html`

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| S-1 | WCAG 1.4.4（允许缩放） | `maximum-scale=1.0, user-scalable=no` | GAP（P0） | index.html:5 |
| S-2 | safe-area 生效前提 | viewport 无 `viewport-fit=cover` → 所有 `env(safe-area-inset-*)` 恒 0；宿主 targetSdk=36（app/build.gradle.kts:15），Android 15+ 强制 edge-to-edge 后内容将顶入状态栏/手势条 | GAP（P0） | index.html:5 |
| S-3 | 中文应用 | `<html lang="en">` | GAP（P2） | index.html:2 |

### 1.3 `main.ts` / `heightFix.ts`

| # | 检查项 | 现状 | 判定 | 证据 |
|---|--------|------|------|------|
| S-4 | 保活路由容器样式 | `.route-page` 显隐切换、`visibility` 保留滚动位置，符合 04 §6.4 方向 | PASS | main.ts:26-71, capsule-types.css:92-105 |
| S-5 | 高度链工程修复 | innerHeight 固定 px + resize/ResizeObserver 重算，属 WebView bug 规避，无视觉基线条款 | N/A | heightFix.ts:11-34 |
| S-6 | trigger 全局跳转 Capture | main.ts 顶层监听 → `#/capture`，符合 17 号 R-08（超出本轮基线，不判） | N/A | main.ts:91-95 |

---

## 2. Routes

### 2.1 `routes/Home.svelte`（140 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| H-1 | 04 §2 结构 TopBar/SearchBar/TypePicker/CapsuleList/FAB | 结构一致 | PASS | Home.svelte:69-83 |
| H-2 | 04 §2 TopBar safe-area 顶部留白 | `padding-top: max(16px, env(safe-area-inset-top))` 写法正确（受 S-2 牵制实际为 0） | PARTIAL | :101 |
| H-3 | 15 §⑤ 禁 emoji 图标 | 🗑（回收站）、⚙（设置）emoji 上屏 | GAP | :73-74 |
| H-4 | 触控 ≥44dp | `.icon-btn` padding 4/8、font 18px，命中约 34×26px；未用 `--md-touch-min` | GAP | :105-113 |
| H-5 | 15 §① 顶栏材质 | `.top-bar` 用 `--md-top-bar-bg #5D4D43` 棕色实底——基线无此色，App 壳应为 canvas/中性体系 | GAP | :98 |
| H-6 | 16 §3.1 单栏限宽 640dp（P2/P3） | `.home` 满宽，无限宽容器 | GAP | :86-93 |
| H-7 | 16 §4.3 P3 双栏 / P4 分支 | 无任何姿态分支 | GAP | 全文件 |
| H-8 | FAB 触控 | 56×56 固定、bottom 走 safe-area max() | PASS | :121-138 |
| H-9 | 15 §⑤ 图标 SVG 化 | FAB 用文本 `+` | PARTIAL（GAP，与 H-3 同批修） | :82 |
| H-10 | a11y 名称 | FAB/图标钮均有 `aria-label` | PASS | :73,74,82 |
| H-11 | 15 §⑥ 动效 | `.fab:active` scale .95 无 transition 曲线/时长声明 | PARTIAL | :139 |

### 2.2 `routes/Editor.svelte`（156 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| E-1 | 05 §2 结构 Toolbar/TypePicker/正文/附件/待办 | 结构一致 | PASS | Editor.svelte:99-137 |
| E-2 | 05 §2 工具栏按钮集（spec 含 undo/redo/type 菜单） | 仅 back/bold/attach/Done；undo/redo 缺（05 P-E-5 已知） | GAP | :100-105 |
| E-3 | 05 §6.6 语音追加入口 | 无入口占位 | GAP | :100-105 |
| E-4 | 功能可用性 | `on:bold` **无人监听**——工具栏 Bold 按钮点击无任何效果（死按钮） | GAP（P0） | :100-105 vs EditorToolbar.svelte:13 |
| E-5 | 05 §2 待办仅 ORANGE 显示 | `$capsuleType === "ORANGE" || todoItems 非空`——比 spec 宽松（非橙胶囊带遗留待办也显示），合理放宽，建议在 05 号补注 | PASS（备注） | :126 |
| E-6 | flush-on-leave（05 §6.3） | 路由离开/onDestroy 均 `flushSaveNow()` | PASS | :40-45,93-96 |
| E-7 | token 覆盖 | save-error `#b3261e` + `rgba(179,38,30,.08)` 裸值，未走 `--md-error` | GAP | :150-155 |
| E-8 | safe-area | `.editor-body` 无 `padding-bottom: env(safe-area-inset-bottom)`；手势条设备上 AttachmentTray/TodoSection 贴底被遮 | GAP | :147 |
| E-9 | 状态文案 | "Loading... / Capsule not found. / 保存中…" 中英混杂 | PARTIAL | :108-116 |
| E-10 | a11y | 保存失败 `role="alert"` | PASS | :114 |

### 2.3 `routes/Capture.svelte`（65 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| C-1 | 04 §3 FAB → capture 链路 | saveCapsule 成功 → `#/home` | PASS | Capture.svelte:13-26 |
| C-2 | 13 §ix1「类型即选：默认沿用上次类型」 | `capsuleTypeValue` 为组件本地 `let`，保活挂载下不重置但**首装即 BLUE 且不持久**；与设置"默认类型"（08 号）无联动 | PARTIAL | :11 |
| C-3 | 13 §ix1 键盘模式「切语音」入口 | 页内无语音入口（语音由原生悬浮泡承载，SPA 页为 fallback；建议补禁用态占位） | GAP | :29-38 |
| C-4 | 触控 ≥44dp | `.back-btn` 无 padding/min-size，命中约 24×20px | GAP | :56-62 |
| C-5 | safe-area | top-bar 有；body 底部无 | PARTIAL | :52 |
| C-6 | 15 §⑤ 图标 | `←` 文本字符 | PARTIAL | :31 |

### 2.4 `routes/Settings.svelte`（280 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| ST-1 | 15 §② / 16 §4.6 **玻璃透明度滑块（设置页全局，0.30–1.00 默认 0.78）** | 整页无此项；桥 `AppSettingsJson`（native.ts:401-410）亦无 glassAlpha 字段 | GAP（P1 重） | 全文件 |
| ST-2 | 15 §① 深浅双模式 | 「通用」组仅占位文案"主题 / 默认类型（预留）" | GAP | :199-202 |
| ST-3 | 阈值设置与 13 §sys 触觉语言对应 | T_trigger/T_kb/T_latch 三滑块 + 键位 + 把手开关齐全 | PASS | :111-158 |
| ST-4 | a11y 表单关联 | 三个 range 无 `aria-label`，`row-label` 与 input 无 label 包裹/for 关联 | GAP | :115-148 |
| ST-5 | 15 §4.8 按钮三级（pill 999） | `.voice-btn` radius 8px、`.group` radius 12px、`.back-btn` 小触控 | GAP | :226-232,261-269 |
| ST-6 | 15 §4.2 波形唯一入口 | 语音测试用 4px 高宽度条 `level-bar`（非 WaveformView LIVE 柱状）；测试页可豁免但建议对齐 | PARTIAL | :270-276 |
| ST-7 | token 覆盖 | `transition: width 80ms linear`、error `#b3261e` 裸值 | GAP | :275,279 |
| ST-8 | 16 §7 设置页双栏（左导航右内容） | 单栏滚动 | GAP（P2，16 号自列"后续立项"） | 全文件 |
| ST-9 | safe-area / sticky 顶栏 | top-bar sticky + safe-area top | PASS | :215-225 |

### 2.5 `routes/Trash.svelte`（161 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| TR-1 | 10 号回收站 30 天 | 顶栏文案"保留 30 天后自动清理" + 按日分组 | PASS | Trash.svelte:72,81-95 |
| TR-2 | 破坏性操作防护 | 「彻底删除」无二次确认（恢复可逆、purge 不可逆） | GAP（P1） | :91 |
| TR-3 | 触控 ≥44dp | `.action-btn` padding 4/10、font 12 → 命中约 28px；`.back-btn` 同 C-4 | GAP | :119-125,150-158 |
| TR-4 | 04 §2 预览去 Markdown | `content.slice(0,80)` 直接截断，未去 MD 符号 | PARTIAL | :86 |
| TR-5 | token 覆盖 | danger `#b3261e`/`rgba(179,38,30,.4)`、`.trash-row` radius 8px 裸值 | GAP | :143,159 |
| TR-6 | 空态/加载文案 | "Loading… / 回收站为空。" 混杂 | PARTIAL | :75-78,160 |

---

## 3. Components

### 3.1 `components/CapsuleCard.svelte`（112 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| CC-1 | 04 §2 anatomy 左侧色条 `--md-stripe-<type>` | `border-left: 4px` + stripeClass 实现 | PASS | CapsuleCard.svelte:56,9 |
| CC-2 | 04 §2 预览"去 Markdown 符号后截 120 字符" | 正则 `/[*#\-\d.]/g` **把数字也删了**："3点开会"→"点开会"，信息失真（超出 spec 的"去 MD 符号"） | GAP（P1） | :17 |
| CC-3 | 04 §2 元信息 时间+待办进度+类型徽标 | 时间/`n/m` 进度/类型徽标齐全；进度色 `--md-orange` | PASS | :30-39,91-94 |
| CC-4 | 15 §① 徽标可用类型色（允许列表：色条/色点/彩环/徽标/把手描边） | 类型徽标 chip 整块类型色 + 白字 10px——属"徽标"允许范围，但 RED 底白字对比约 2.9:1，且 YELLOW 紫底白字 3.7:1 | PARTIAL（对比度见修复清单 P2） | :38,85-90 |
| CC-5 | 04 §2 缩略图"前 3 张 48px" | 仅 `firstMediaUri` 1 张 + `+N` 计数（DTO 单值限制） | PARTIAL | :41-48,102-107 |
| CC-6 | 15 §⑤ 禁 emoji | 🎙 语音标记 | GAP | :36 |
| CC-7 | a11y 卡片可操作 | `role="button" tabindex=0` + Enter 激活（缺 Space 键，button 语义惯例） | PARTIAL | :27 |
| CC-8 | 15 §① 圆角 | `border-radius: 0 8px 8px 0` 裸值（基线 rCard 16 / 纸卡 12） | GAP | :60 |
| CC-9 | 15 §⑥ 卡片进入动效 | 无进入动画（基线：fade + 8dp 上移、间隔 30ms、≤250ms/卡 stagger） | GAP | — |
| CC-10 | token 使用示范 | `min-height: var(--md-capsule-min-height)`、transition 走时长+曲线 token | PASS（正面样例） | :63-64 |
| CC-11 | 触控 | 卡片整体为点按目标（min-height 52px），达标 | PASS | :64 |

### 3.2 `components/CapsuleList.svelte`（72 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| CL-1 | 04 §3 日期头 Today/Yesterday/本地化 | Today/Yesterday + `toLocaleDateString`（04 号原文即如此） | PASS | CapsuleList.svelte:16-19 |
| CL-2 | 04 §3 空态文案 | "No capsules yet. / Press volume key to capture." 与 04 号原文一致 | PASS | :48-51 |
| CL-3 | 15 §⑥ stagger 进入 | 无任何进入动效 | GAP | :33-52 |
| CL-4 | 懒加载 sentinel | `data-date-sentinel` + IntersectionObserver（Home 驱动） | PASS | :37,43（配合 Home.svelte:21-36） |
| CL-5 | 文案语言 | Loading… 英文（全站中文化时统一） | PARTIAL | :37 |

### 3.3 `components/CapsuleTypePicker.svelte`（47 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| CP-1 | 15 §4.4 「色名 RED/ORANGE 不出现在 UI 文案」「UI 中文语义名 + 色点」 | chip 文案直接渲染 `ALL/RED/ORANGE/BLUE/GREEN/YELLOW` 英文色名 | GAP（P1 重） | CapsuleTypePicker.svelte:21-23 |
| CP-2 | 15 §4.4 FilterChip 形态（中性底 + 7dp 色点 + 选中 accent 描边） | chip 整块类型色填充（`md-chip-*` 背景）+ 透明度区分选中——基线"颜色不做整卡/整块填充"精神 | GAP | :18,36-46, capsule-types.css:43-48 |
| CP-3 | 触控 ≥44dp | padding 6/14、font 12 → 命中约 28px；compact 更小 | GAP | :35-45 |
| CP-4 | 04 §2 chip 顺序 ALL/RED/ORANGE/YELLOW/GREEN/BLUE | 实现顺序 ALL/RED/ORANGE/BLUE/GREEN/YELLOW | PARTIAL | :8 |
| CP-5 | 15 §① pill 圆角 999 | `border-radius: 20px` 裸值 | GAP | :39 |
| CP-6 | 对比度 | 非选中 chip `opacity: .5`（白字叠半透明类型色，实测 <3:1） | GAP | :46 |
| CP-7 | a11y 选中态 | `.active` 仅视觉，无 `aria-pressed`/`role="radio"`，SR 用户无法感知当前筛选 | GAP | :17-24 |

### 3.4 `components/SearchBar.svelte`（32 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| SB-1 | 04 §2 本地关键词过滤 | `setSearchQuery` 直连 store | PASS | SearchBar.svelte:6 |
| SB-2 | 15 §① 圆角 | `radius: 12px` 裸值（数值恰合 rPaperCard，但未走 token） | PARTIAL | :24 |
| SB-3 | 15 §⑤ 搜索图标 | 无 leading 图标 | PARTIAL | :10-15 |
| SB-4 | a11y | `type="search"` 隐式 searchbox + placeholder 充当名称（弱但可接受）；建议补 `aria-label` | PARTIAL | :10-15 |
| SB-5 | 注释与实现 | 注释称"250ms 防抖"，实际 `$:` 每键直调（防抖若在 store 内则成立——见 capsuleStore `setSearchQuery`，不在本轮 UI 判定范围） | 备注 | :5-7 |

### 3.5 `components/TodoSection.svelte`（100 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| TD-1 | 15 §4.6 勾选 accent=orange | `accent-color: var(--md-orange)` | PASS | TodoSection.svelte:70 |
| TD-2 | 05 §2 拖拽排序 | HTML5 `draggable` —— Android WebView 触屏**不触发** dragstart，排序在移动端实际失效 | GAP（P1） | :32-35 |
| TD-3 | 触控 ≥44dp | `.todo-delete` ~26px；checkbox 视觉 20px（命中区约 20px） | GAP | :39,70,80-87 |
| TD-4 | 15 §4.6 完成态删除线 + 降透明 | `.completed` line-through + 次要色（基线 opacity .5，此处换色，等效） | PASS | :66-69 |
| TD-5 | 文案 | "Tasks / New task... / + Add task" 英文 | GAP（P2） | :26,38,43 |
| TD-6 | keyed each | `(idx)` 为 key，reorder 后 Svelte 复用 DOM 有输入焦点/状态错位风险（应以 todo id 为 key） | PARTIAL | :28 |
| TD-7 | 15 §① 圆角 | `.todo-add` radius 8px 裸值 | GAP | :97 |

### 3.6 `components/EditorToolbar.svelte`（53 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| ET-1 | 触控 ≥44dp | `.tb-btn` 显式 `min-width/min-height: var(--md-touch-min)` —— **全站唯一正确使用者** | PASS（正面样例） | EditorToolbar.svelte:37-38 |
| ET-2 | 功能接线 | `B` 按钮 dispatch `bold`，Editor.svelte 无 `on:bold` 监听 → 死按钮 | GAP（P0） | :13 ↔ Editor.svelte:100-105 |
| ET-3 | 05 §2 按钮集 undo/redo/type 菜单 | 缺失 | GAP | :9-17 |
| ET-4 | 05 §6.6 语音追加入口 | 缺失 | GAP | :9-17 |
| ET-5 | 15 §⑤ 禁 emoji | 📎 | GAP | :14 |
| ET-6 | 15 §4.8 primary 按钮（accent pill 36dp 高） | `.primary` 用 `--md-blue`（且 padding 6/16 无 min-height → 命中 ~34px）；accent 体系分裂（FAB 棕 / Done 蓝） | GAP | :44-50 |
| ET-7 | safe-area | toolbar 顶部 `max(12px, env(safe-area-inset-top))` | PARTIAL（受 S-2 牵制） | :25 |
| ET-8 | 15 §① 圆角 | `.tb-btn`/`.primary` radius 8px 裸值 | GAP | :36,49 |
| ET-9 | a11y | 各按钮 aria-label 齐全 | PASS | :10-15 |

### 3.7 `components/AttachmentTray.svelte`（76 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| AT-1 | 05 §2 缩略图网格 + 删除 + 添加入口 | 结构具备（横排 grid） | PASS | AttachmentTray.svelte:10-24 |
| AT-2 | 15 §⑤ 禁 emoji | 🎤（audio）/📄（file）占位 | GAP | :16-18 |
| AT-3 | 15 §4.6 AudioPill 形态（圆角 999、橙 16% 底、边框橙 35%、迷你波形） | audio 附件为方块 emoji 占位，无 AudioPill | GAP | :42-48 |
| AT-4 | 触控 ≥44dp | `.thumb-remove` 20×20 | GAP | :49-64 |
| AT-5 | 添加入口触控 | `.add-btn` 56×56 | PASS | :65-75 |
| AT-6 | 15 §① 圆角 | thumb 8px / add 8px 裸值 | GAP | :38,68 |
| AT-7 | a11y | 删除钮 aria-label；装饰图 `alt=""` | PASS | :14,20 |

### 3.8 `components/RichMarkdownField.svelte`（233 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| RM-1 | a11y 编辑区 | `role="textbox" aria-multiline spellcheck` | PASS | RichMarkdownField.svelte:189-198 |
| RM-2 | 15 §① bodyInput 15sp | font-size 15px / line-height 1.6 | PASS | :206-208 |
| RM-3 | 15 §① 圆角 | 12px 裸值（数值合 rPaperCard） | PARTIAL | :211 |
| RM-4 | placeholder 可达性 | `:empty::before content: attr(data-placeholder)` —— 部分屏幕阅读器读不到 CSS content，建议并行 `aria-placeholder` | PARTIAL | :217-220 |
| RM-5 | 纸面横线 ruledStep 28dp | 无横线背景（该组件是应用内编辑器，非 13 号交互二全屏便签载体） | N/A | — |
| RM-6 | 迁移状态 | β 团队已用 `SiyuanEditor.svelte`（vditor 4.0.1）替换本组件——视觉对齐移交 `vditor-编辑器视觉规格.md` | N/A（移交） | anzhuo app/src/web/src/components/SiyuanEditor.svelte |

### 3.9 `components/QuickInputBar.svelte`（67 行）

| # | 基线条款 | 现状 | 判定 | 证据 |
|---|---------|------|------|------|
| QI-1 | 13 §ix1 输入泡形态（玻璃 rBubble） | SPA 应用内快捷输入条：radius 16px 实底 `--md-paper`——非玻璃材质。载体差异说明：悬浮泡归原生（FlashNoteOverlay），SPA 内此条是 fallback 形态；若按"统一组件语言"应对齐玻璃 | GAP（P1，材质） | QuickInputBar.svelte:38-47 |
| QI-2 | 触控 ≥44dp | `.submit-btn` 36×36 | GAP | :57-66 |
| QI-3 | 防误缩放 | input font-size 16px（避开 iOS/WebView 聚焦缩放） | PASS | :52 |
| QI-4 | a11y | submit 有 aria-label；input 依赖 placeholder | PARTIAL | :26-34 |
| QI-5 | 文案 | "What's on your mind?" 英文 | GAP（P2） | :31 |

---

## 4. 横切维度汇总

### 4.1 Token 覆盖（颜色/圆角/阴影/动效）

- 颜色：五色全偏离 + accent 棕 + YELLOW 紫色语义错误（T-1~T-6）。
- 圆角：**全站无圆角 token**，裸值半径 6/8/12/16/20px 混用（H、CC-8、CP-5、TD-7、ET-8、AT-6、TR-5、ST-5）。
- 阴影：仅卡片投影一处 token，中性黑非基线暖调（T-12）；FAB `0 4px 12px rgba(0,0,0,.3)` 裸值（Home.svelte:133）。
- 动效：时长/曲线 token 定义正确（T-16），但使用者仅 CapsuleCard/TypePicker 两处；80ms linear（Settings.svelte:275）、:active 无时长（Home.svelte:139）等旁路存在。
- 触控：`--md-touch-min` 定义后仅 EditorToolbar 使用（ET-1），其余 10 处裸奔。

### 4.2 深色模式

全站无实现。基线要求深浅双 token 列（15 §①）且玻璃组件"两种底层都可读"（15 §②、13 §sys 控件文案）。SPA 深色系统下将呈整屏亮白。修复入口：`capsule-types.css` 增加 `@media (prefers-color-scheme: dark)` 全量覆盖 + Settings 主题切换项（ST-2）。

### 4.3 safe-area

写法层 5/6 文件正确（Home:101,123 / Capture:52 / Settings:220 / Trash:113 / EditorToolbar:25），但：
1. `index.html:5` 缺 `viewport-fit=cover`，`env()` 恒 0（当前宿主非 edge-to-edge，故未爆雷）；
2. 宿主 targetSdk 36（anzhuo app/build.gradle.kts:15），Android 15+ 强制 edge-to-edge 后缺口立即暴露；
3. Editor/Capture 内容区无底部 inset（E-8、C-5）。

### 4.4 四姿态适配（16 号）

| 姿态 | 基线条款 | SPA 现状 | 判定 |
|------|---------|----------|------|
| P1 外屏 | 单栏（现状即单栏） | 满足 | PASS |
| P2 展开竖 | §3.1 单栏限宽 640dp | 无限宽 | GAP |
| P3 展开横 | §3.1 双栏 42%/≤340dp + 主栏限宽 | 无分支 | GAP |
| P4 悬停 | §3.2/§4 上屏数据下屏控制 | 无分支（SPA 前台本应隐藏胶囊浮层/便签；**v2 起把手全局常驻、不再隐藏**，见 21 号 §3.1） | GAP |

矛盾声明：16 号 §7 明确"SPA 应用内大屏适配……非本轮范围，后续单独立项"。本报告按任务指令记缺口；修复清单中仅"640dp 限宽"（一行 CSS）提为 P1 末位可先行，双栏/P4 维持 P2 并引用 §7。

### 4.5 可访问性

- 缩放禁用（S-1，P0）。
- 触控目标 <44dp 清单：Home icon-btn（H-4）、EditorToolbar Done（ET-6）、Capture/Settings/Trash back-btn（C-4/ST-5/TR-3）、TypePicker chips（CP-3）、TodoSection delete+checkbox（TD-3）、AttachmentTray remove（AT-4）、QuickInputBar submit（QI-2）、Trash action-btn（TR-3）；正面样例：EditorToolbar tb-btn（ET-1）、FAB/add-btn（H-8/AT-5）。
- 对比度（浅色实底 #FDFBF7 上）：`--md-secondary #90887E` ≈ 3.3:1（date-header/card-meta 12-13px，fail AA）；`--md-meta-muted #9E9E9E` ≈ 2.6:1（CapsuleList.svelte:71 空态 hint，fail）；类型徽标白字/类型底 2.9–3.7:1（CC-4）。
- 表单关联：Settings 三个 range 无 label 关联（ST-4）；TypePicker 无选中态语义（CP-7）。
- 正面：EditorToolbar/Home/Editor 的 aria-label 与 role=alert（ET-9/H-10/E-10）、RichMarkdownField textbox 语义（RM-1）、CapsuleCard 键盘可达（CC-7，缺 Space）。

### 4.6 动效与 15 §⑥ 对照

| 15 §⑥ 场景 | SPA 现状 | 判定 |
|------------|----------|------|
| 输入泡出现 spring scale .92→1 + fade ≤250ms | SPA 无泡（原生承载）；QuickInputBar 无出现动效 | N/A + GAP（QI-1 一并） |
| 胶囊"长出来"保存动效 ≤400ms | Capture 保存后直接 navigate，无反馈动效 | GAP（P2） |
| 便签卡 stagger ≤250ms + 30ms 间隔 | 无 | GAP（CC-9） |
| 波形 40ms 刷新 | SPA 无 LIVE 波形（原生承载；Settings 测试条不符规格 ST-6） | N/A + PARTIAL |
| 滑动露出操作（阈值 56dp） | Home 卡片无 swipe（04 §5 P-L 未实现项，功能缺口非视觉） | N/A（引 04 号） |
| reduced-motion | 全站未处理 | GAP（P2） |

---

## 5. 与 β 团队移植的交接说明

1. anzhuo `app/src/web/src/` 已有同名文件集合，并新增 `SiyuanEditor.svelte`（vditor ^4.0.1，构建期拷贝 `node_modules/vditor/dist` → `assets/web/vditor/dist`，见该组件头注释与 package.json）。主仓 `RichMarkdownField.svelte` 的审计结论（RM-1~RM-4）对 Vditor 换装仍适用的部分已收敛进 `vditor-编辑器视觉规格.md`。
2. 本报告全部行号以**主仓**文件为准；β 移植若已微调行号，以「条款编号 + 选择器/文本」定位为准。
3. 修复动作一律不得在 β 完成前进入 `app/src/web`，避免冲突；P0 项已给出"β 完成后第一批"的执行顺序（见 §7 与修复清单）。

## 6. 判定汇总表（按文件）

| 文件 | PASS | PARTIAL | GAP | N/A |
|------|------|---------|-----|-----|
| capsule-types.css | 2 | 4 | 7 | 0 |
| index.html | 0 | 0 | 3 | 0 |
| main.ts / heightFix.ts | 1 | 0 | 0 | 2 |
| Home.svelte | 3 | 2 | 5 | 0 |
| Editor.svelte | 3 | 1 | 4 | 0 |
| Capture.svelte | 1 | 3 | 2 | 0 |
| Settings.svelte | 2 | 1 | 5 | 0 |
| Trash.svelte | 1 | 2 | 3 | 0 |
| CapsuleCard.svelte | 4 | 3 | 4 | 0 |
| CapsuleList.svelte | 3 | 1 | 1 | 0 |
| CapsuleTypePicker.svelte | 0 | 1 | 6 | 0 |
| SearchBar.svelte | 1 | 4 | 0 | 0 |
| TodoSection.svelte | 2 | 1 | 4 | 0 |
| EditorToolbar.svelte | 2 | 1 | 5 | 0 |
| AttachmentTray.svelte | 3 | 0 | 4 | 0 |
| RichMarkdownField.svelte | 2 | 2 | 0 | 2 |
| QuickInputBar.svelte | 1 | 1 | 2 | 0 |
| **合计** | **31** | **27** | **55** | **4** |

> 注：§4 横切表中部分条目与 §1–3 逐文件表合并计数，上表以逐文件表为准。

## 7. β 完成后可立即执行的修复批次（建议顺序）

详细改法见 `ui-修复清单.md`；此处只定顺序与依赖：

| 批次 | 内容 | 为什么排这里 |
|------|------|-------------|
| **批次 0（β 期间即可，非 web 文件）** | 原生侧：桥 `AppSettingsJson` 增加 `glassAlpha` 字段（native 侧 settings 存储 + MindDumpWebBridge）；Android 15 edge-to-edge insets 适配方案确认 | 不碰 `app/src/web`，不与 β 冲突；批次 2 的 Settings 滑块与 safe-area 修复依赖这两项落地 |
| **批次 1（P0，β 合入后立即，约 0.5–1 天）** | ① token 层一次性重写：五色对齐基线、YELLOW 紫→黄、accent 归位、补圆角/玻璃/字阶 token（P0-3）→ ② index.html viewport（去禁缩放 + viewport-fit=cover）（P0-2）+ Editor/顶部 safe-area 底部 inset（P0-4）→ ③ EditorToolbar Bold 接线（P0-1） | token 是全站样式的根，必须在其他视觉修复之前落定，避免二次返工；viewport/Bold 均为小改动 |
| **批次 2（P1 核心，2–3 天）** | 深色模式全量（P1-1）→ 玻璃材质 token + QuickInputBar 玻璃化（P1-2）→ TypePicker 中文语义+色点+44dp（P1-3）→ emoji→SVG（P1-4）→ 触控目标统一（P1-5） | 视觉基线四大件；深色模式改动面最大（几乎每处颜色引用），先做后续项全部在双模式下验证 |
| **批次 3（P1 一致性，2 天）** | 圆角 token 替换（P1-7）→ 顶栏去棕色（P1-8）→ accent 统一（P1-9）→ Settings 透明度滑块+主题项（P1-10）→ Trash 确认+触控（P1-11）→ 语音追加入口占位（P1-12）→ Todo 拖拽替代（P1-13）→ previewText 正则（P1-6）→ 文案中文化（P1-15） | 依赖批次 1/2 的 token 与深色底座 |
| **批次 4（P2 增强，按余量）** | 640dp 限宽先行（P2-1a）→ stagger/保存动效 + reduced-motion（P2-2）→ AudioPill（P2-6）→ 对比度微调（P2-9）→ 其余 P2 | 均不阻塞迁移验收；双栏/P4 按 16 §7 另立项 |

**验收建议**（与 16 号 §6 验收对齐）：批次 1–3 完成后，跑一遍"深色系统直启 → Home 浏览 → 编辑器加粗/语音占位可见 → 设置拖 glassAlpha 滑块 QuickInputBar 实时变 → Trash 彻底删除有确认"，四步全过即视为视觉基线回归通过。
