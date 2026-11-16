# anzhuo 原生 UI 面差距清单（视觉基线对照）

| 字段 | 值 |
|------|-----|
| 日期 | 2026-11-13 |
| 范围 | anzhuo 仓 `service/`（悬浮层、通知、瓷贴）、`app/`（宿主主题、WebView 容器）、`core/`（类型语义）中**用户可见/可感**的 UI 面 |
| 基线 | 15 号（视觉组件/玻璃/纸面/动效/触觉唯一基线）、13 号（三交互形态）、16 号（四姿态位置矩阵） |
| 用途 | 后续原生 UI 任务的输入（与 SPA 侧 `ui-修复清单.md` 平行）；本轮**只读**，不含任何代码改动 |
| 审计基准 | migration-nov-design 分支主工作树；`.claude/worktrees/` 下的并行 agent 分支仅作趋势参考，不作为现状判定 |

---

## 0. 面盘点总表

| # | UI 面 | 载体（文件） | 基线归属 | 现状 |
|---|-------|-------------|---------|------|
| N1 | 输入泡/悬浮便签（交互一+编辑） | `service/.../overlay/FlashNoteOverlayActivity.kt`（337 行）、`flashnote/ui/FlashNoteOverlayContent.kt`（477 行） | 13 §ix1 / 15 §4.1 | 有实现，**材质/色彩/动效/触觉全面未接基线** |
| N2 | 边缘把手（智能侧栏入口） | 计划 `service/.../overlay/sidebar/` | 15 §4.5 / 16 §4.1 / 21 §3 | **计划（05 号）**：全局常驻 + 轻点/右滑侧栏 + 系统手势避让 |
| N3 | 胶囊浮层（交互三） | — | 13 §ix3 / 15 §4.3 / 16 §4.4 | **0 实现** |
| N4 | 全屏便签（交互二） | — | 13 §ix2 / 15 §③ | **0 实现** |
| N5 | 触发回退通知 | `service/TriggerNotificationEntry.kt`（183 行） | —（品牌一致性） | 有实现，系统图标/无品牌色 |
| N6 | 胶囊提醒通知 | `service/ReminderNotificationHelper.kt`（118 行） | 10 号 | 有实现，同 N5 |
| N7 | 快速设置瓷贴 | `service/FallbackTileService.kt`（30 行） | — | 骨架 |
| N8 | 应用宿主主题 | `app/.../ui/theme/`（Color/Theme/Type.kt） | 15 §① | **Compose 模板紫色未替换** |
| N9 | WebView 容器 insets | `app/.../MainActivity.kt`、`web/MindDumpWebView.kt` | 16 §3 安全区 | 无 edge-to-edge 适配（targetSdk 36 强制项） |
| N10 | 四姿态技术基座 | — | 16 §2 PostureBus | **0 实现** |
| N11 | 胶囊类型语义 | `core/.../FlashCapsuleEntity.kt`（CapsuleTypeValues）↔ service 悬浮层引用 | 15 §① 五色语义 | **双轨分裂**（详见 N-11） |

---

## N1 悬浮层（FlashNoteOverlayActivity + FlashNoteOverlayContent）——差距最多的一面

| # | 条款 | 现状 | 证据 |
|---|------|------|------|
| N1-1 | 15 §② 玻璃 MindDumpGlassStyle（blur18 + saturate1.4 + tint@α + white@13% 描边 + 0 14dp 44dp@45% 投影） | `Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp)` 不透明 M3 Surface，无 Haze/blur，无 alpha 通道 | FlashNoteOverlayContent.kt:104-109 |
| N1-2 | 15 §② glassAlpha 全局滑块 0.30–1.00（悬浮层实时跟随，16 §4.6） | 组件无任何 alpha 参数；桥 `AppSettingsJson` 亦无 glassAlpha 字段（native.ts:401-410） | FlashNoteOverlayContent.kt:77-98 |
| N1-3 | 15 §① MindDumpTokens 五色 | 色彩全部来自 `MaterialTheme.colorScheme.*`（模板紫主题，见 N8）；类型色点用 `CapsuleType.colorArgb`（旧值，见 N-11） | FlashNoteOverlayContent.kt:68-74,107,330 等 |
| N1-4 | 15 §4.1 TypeChip 五色 24dp（sel 描边 white@65%）+ 语义名 | 自绘 8dp 色点 + 2/3dp 描边 + 右侧单独 label；触控目标 32dp；无"类型即选"单行 chip 语言 | FlashNoteOverlayContent.kt:200-242 |
| N1-5 | 15 §4.2 WaveformView 唯一波形入口（LIVE：柱宽 3dp/间距 2dp/高 16–20dp/40ms 刷新；色=类型色） | 自绘 Canvas **折线**（stroke path），无柱状规格、无类型色（用 `colorScheme.primary`） | FlashNoteOverlayContent.kt:325-369 |
| N1-6 | 15 §① 圆角（rBubble 26 / rSheet 22 / 内容卡 12） | sheet 20dp、输入框 14dp、图标钮 10dp 各自为政 | FlashNoteOverlayContent.kt:106,137,394,412,430 |
| N1-7 | 15 §⑥ 输入泡出现动效 spring(0.8f, MediumLow) scale .92→1 + fade ≤250ms | 无任何入场动画（`window.setWindowAnimations(0)` 且 Compose 无 animate*） | FlashNoteOverlayActivity.kt:251, FlashNoteOverlayContent.kt 全文 |
| N1-8 | 15 §⑥ 胶囊"长出来"保存动效 ≤400ms + SUCCESS 触觉 | 保存成功 = `Toast "已保存"`（系统样式） | FlashNoteOverlayActivity.kt:204 |
| N1-9 | 15 §⑦ 触觉五语义收口 `ui/haptics/Haptics.kt`（DOWN 20ms@120 / KEYBOARD_ZONE 15ms@200 / TRIGGER (0,30,70,30) / LATCH 60ms@255 / SUCCESS pattern） | `pulseTriggerFeedback()` 直调 Vibrator 45ms oneShot DEFAULT_AMPLITUDE，未收口、参数不符 | FlashNoteOverlayActivity.kt:320-336 |
| N1-10 | 触控 ≥44dp | 图标钮 36dp（相册/拍照/录音）、保存钮 40dp、类型点 32dp、媒体删除 IconButton 20dp | FlashNoteOverlayContent.kt:219,309,393,411,429,462 |
| N1-11 | 15 §③ 纸面材质（待办/便签卡：横线 28dp、纸卡 12dp 圆角、勾选 orange） | 待办区/输入区均为 M3 Surface+OutlinedTextField，无纸面语言 | FlashNoteOverlayContent.kt:131-161,245-286 |
| N1-12 | 深浅双模式（15 §①） | 跟随 MaterialTheme（模板主题有 dark 方案但色值是模板紫，非基线）；Activity 已正确处理系统栏图标明暗（:263-273，此点 PASS） | FlashNoteOverlayActivity.kt:263-273 |
| N1-13 | 16 §4.2 P4 悬停分支（上屏数据/下屏控制板、LIVE 大波形 64dp、按钮 ≥56dp） | 无姿态分支（依赖 N10 PostureBus，0 实现） | 全文 |

**建议的改造顺序**（供原生 UI 任务排期）：
1. 建 `ui/theme/MindDumpTokens.kt`（五色+中性+字阶+圆角，对齐 15 §① 表）替换 `ui/theme/Color.kt` 模板紫（N8 一并解决）；
2. 建 `ui/glass/MindDumpGlass.kt`（Haze 配方 + `LocalGlassAlpha`），悬浮层 Surface 换玻璃；Settings 通道加 `glassAlpha`（0.30–1.00 默认 0.78）；
3. 建 `ui/haptics/Haptics.kt` 收口五语义，替换 `pulseTriggerFeedback` 直调；
4. TypePickerRow 换 TypeChip 规格（24dp chip + sel 描边 + 44dp 命中）；波形换 WaveformView 封装（柱状 LIVE）；
5. 入场动画（`scaleIn(initialScale=.92f) + fadeIn` + spring(0.8f, MediumLow)，≤250ms）与保存 SUCCESS pattern 触觉。

## N2 边缘把手 —— 计划（05 号 / 21 号 v2）

规格要点（实现验收基准）：视觉 6×64dp 淡灰玻璃胶囊、热区 40×96dp、**alpha 恒 0.85 不跟滑块**、全局常驻（应用后台/其他应用上方；面板打开时隐藏）、外缘距屏幕边缘 max(16dp, systemGestureInset+6dp)、轻点/右滑 ≥24dp 打开 21 号侧栏面板（轻震）、垂直拖拽+位置记忆、长按重置；上滑便签/双击录音待 M06/M07；16 §4.1 四姿态位置（P1 右缘 y=40% / P2,P3 按侧边设置 / P4 铰链上方右缘）。

## N3 胶囊浮层 —— 0 实现（13 §ix3 / 16 §4.4）

规格要点：右 64% 玻璃面板（P1）→ **展开固定 320dp 右栏**（16 §9 Q9 定稿）→ P4 全宽数据区；CapsuleRow 彩环泡行（高 36dp、环 12dp/2.5dp、左滑 56dp 露 置顶/删除）；FilterChip 五色顶部；删除带撤销 snackbar（16 §4.6 P4 时 snackbar 在下屏）。

## N4 全屏便签 —— 0 实现（13 §ix2 / 15 §③）

规格要点：近不透明纸面（浅 #F5F3EE / 深 #1F232A）、横线 ruledStep 28dp 与行高严格对齐、PaperCard（白 50% 叠加、24dp 横线格、12dp 圆角、投影 rgba(80,60,20,.1)）、PaperChecklist 勾选 orange、AudioPill（圆角 999、橙 16% 底、边框橙 35%）、底部常驻"按住说话"捕获条；P3 双栏（左列表 42%/≤340dp + 右详情联动，16 §9 Q7）。

## N5/N6 通知面

| # | 条款 | 现状 | 证据 |
|---|------|------|------|
| N5-1 | 品牌一致性（任务口径） | small icon 用 `android.R.drawable.ic_dialog_info` 系统图标——通知栏无品牌识别；service 模块无自建 drawable 资源 | TriggerNotificationEntry.kt:63,100,134；ReminderNotificationHelper.kt:70 |
| N5-2 | 语义色 | 无（NotificationColorized 不启用）；建议：图标用白色 glyph，accent 色经 `setColorized(true)` + `setColor(0xFF0A84FF)`；RED 通道提醒可用 `#E5484D` | ReminderNotificationHelper.kt:20-35（已有 RED/DEFAULT 双通道，方向 PASS） |
| N5-3 | 渠道与文案 | 渠道名/动作走 strings 资源（本地化 OK）；唤醒兜底 IMPORTANCE_HIGH + fullScreenIntent、锁屏 VISIBILITY_PUBLIC | TriggerNotificationEntry.kt:62-75,99-108,171-182 |

建议：新增 `service/src/main/res/drawable/ic_stat_minddump.xml`（白 glyph，Material Symbols outlined mic/notes 双枚）替换三处 `ic_dialog_info`；`app` 侧 `res/values` 声明 `minddump_accent = #0A84FF`。

## N7 快速设置瓷贴

`FallbackTileService.kt` 30 行骨架：icon 走系统默认。建议与 N5 共用品牌 glyph；label 用 strings（已接入与否不影响视觉基线，低优先）。

## N8 应用宿主主题（Compose 模板紫未替换）

| # | 现状 | 证据 |
|---|------|------|
| N8-1 | `Color.kt` 全部为 Android Studio 模板色（Purple80 `0xFFD0BCFF`、Purple40 `0xFF6650a4` 等） | app/.../ui/theme/Color.kt:5-11 |
| N8-2 | 悬浮层（N1）与未来原生设置页均消费该主题 → 模板紫将直接上屏，与基线 accent `#0A84FF` 冲突 | FlashNoteOverlayContent.kt:107,330,395 等 colorScheme 引用 |

**改法**：`MindDumpTokens.kt` 定义基线色（五色 + canvas `#0B0D10`/`#F2F3F5` + fg 三层 + paper `#1F232A`/`#F5F3EE`），`Theme.kt` 内映射 `lightColorScheme/darkColorScheme(primary = accent, surface = canvas, …)`。此步是 N1 全部颜色改造的前置。

## N9 WebView 容器 insets（Android 15 edge-to-edge）

| # | 现状 | 证据 |
|---|------|------|
| N9-1 | `MainActivity`/`MindDumpWebView` 无 `WindowCompat.setDecorFitsSystemWindows`/`WindowInsets` 任何处理；targetSdk=36 在 Android 15+ **强制** edge-to-edge → WebView 内容直接顶入状态栏/手势条区域 | app/build.gradle.kts:15；grep MainActivity.kt/MindDumpWebView.kt 零命中 insets API |
| N9-2 | 与 SPA 侧联动：`index.html` 缺 `viewport-fit=cover`（修复清单 P0-2），即使原生放行 insets，`env()` 仍取不到值 | 见 ui-审计报告.md S-2 |

**改法**（原生侧，批次 0）：MainActivity 对根布局施加 `WindowInsets.safeDrawing` padding（或 `setOnApplyWindowInsetsListener` 把 systemBars insets 转 padding），让 WebView 从安全区开始绘制；同时确认状态栏透明（悬浮层 Activity 已做，MainActivity 未验证）。此项与 P0-2/P0-4 是同一条链路的两侧，**任缺一侧都会遮挡**。

## N10 四姿态技术基座（PostureBus）—— 0 实现

16 §2 要求：`androidx.window:window-windowmanager:1.1+`、`ui/fold/PostureBus.kt`（姿态枚举 COVER/FLAT_PORTRAIT/FLAT_LANDSCAPE/HOVER + StateFlow + Activity 喂入 + metrics 兜底）。grep `WindowInfoTracker|FoldingFeature|PostureBus` 在 app/service 主树零命中。libs.versions.toml 亦无 androidx.window 依赖。**这是 16 号 §6 实施清单 7 项中的第 1/2/7 项，全部未动**；SPA 与悬浮层的所有姿态分支（N1-13、审计报告 §4.4）都被它阻塞。

## N-11 胶囊类型语义分裂（数据模型 ↔ 视觉五色）

| 轨道 | 枚举 | 色值 | 位置 |
|------|------|------|------|
| 主树数据层 | `CapsuleTypeValues`：RED/ORANGE/YELLOW/GREEN/BLUE（颜色语义，与 15 §① 五色语义对齐） | 常量字符串，无色值 | core/.../local/FlashCapsuleEntity.kt:57-58 |
| 主树悬浮层 UI | 引用 `core.data.local.CapsuleType`：IMPORTANT("重要" #E74C3C)/TODO("待办" #E67E22)/FLASH("闪念" #2D6DB5)/CHAT("聊天" #00B894)/INSPIRATION("灵感" #9B59B6) | 旧 v1 语义 + 旧色 | FlashNoteOverlayContent.kt:60-74（该类在主树 core 中**不存在**，见下） |
| 并行 worktree | `enum class CapsuleType(label, colorArgb)` 即上表旧语义 | .claude/worktrees/agent-*/core/.../CapsuleType.kt:10-15 | worktree 分支 |

**问题**：
1. 悬浮层展示的类型集（重要/待办/闪念/聊天/灵感）与数据层、SPA 列表（RED/ORANGE/YELLOW/GREEN/BLUE → 重要/待办/灵感/会议/笔记）**不一致**——同一条胶囊在悬浮层与 Home 列表会呈现不同类型语义；"会议(GREEN)"类型在悬浮层无法选择；
2. 灵感色 `#9B59B6`（紫）与基线 YELLOW `#FFD60A`（黄）冲突，且与 SPA token 现状错误（`--md-yellow: #9D7CF7` 紫）**巧合地同为紫色系**——两边都错向紫色，说明上游有一份紫色旧设计稿在被引用，需要一并纠正；
3. 主树 `core/data/local/` 目前**没有** CapsuleType.kt，service 引用它说明主树当前可能编译不过或该引用来自未合并分支——迁移合入时必须收敛为单一来源。

**改法**：以 15 §① 五色语义为唯一标准：RED=重要/ORANGE=待办/YELLOW=灵感/GREEN=会议/BLUE=笔记；`CapsuleType.colorArgb` 五值替换为 `0xFFE5484D/0xFFFF9F0A/0xFFFFD60A/0xFF30D158/0xFF0A84FF`；CHAT/FLASH 若为 v1 遗留数据需给迁移映射（FLASH→YELLOW、CHAT→BLUE 或产品决策），并同步 SPA `--md-yellow`（P0-3）。

## 附：与 SPA 修复清单的依赖关系

| 原生侧动作 | 阻塞的 SPA 修复项 |
|-----------|------------------|
| 桥 `AppSettingsJson` 增加 `glassAlpha`、`defaultCapsuleType`、`theme` 字段 | P1-10、P1-1（主题切换）、C-2 |
| MainActivity insets 适配（N9） | P0-2/P0-4 的实际生效 |
| Todo 桥补稳定 id | P1-13 |
| 附件时长/DTO 扩展（前 3 张缩略图、audio 时长） | P2-6、CC-5 |
| PostureBus（N10） | P1-15/P2-1/P2-9 的分支触发源 |

> 以上原生动作全部不触碰 `app/src/web`，可在 β 移植期间并行执行（对应审计报告 §7 批次 0）。
