# 闪念胶囊浮窗（基于参考图）AI 原型说明文档

状态：`可执行草案`  
更新时间：`2026-04-06`  
适用范围：`阶段 1：在任意前台应用上方展示闪念胶囊输入入口`

---

## 1. 目标与产出

### 1.1 目标

- 基于参考图还原一套「侧边竖向胶囊流」浮层原型。
- 可用于 AI 原型工具（Figma AI、v0、Uizard、即时设计 AI）一键生成低/中保真界面。
- 为后续 Android 实现提供统一视觉与交互锚点。

### 1.2 产出内容

- 主界面布局说明（宿主背景 + 浮层胶囊列表）。
- 组件级视觉规范（尺寸、圆角、颜色、阴影、间距）。
- 状态规范（默认、选中、悬停、拖拽、收起）。
- AI 可直接使用的 Prompt 模板（中文 + 英文）。

---

## 2. 参考图视觉分析（要点）

### 2.1 整体结构

- 背景是「被压暗的宿主应用」列表页，用于强调悬浮层处于前景。
- 右侧为竖向胶囊消息流，呈「聊天气泡」视觉节奏。
- 顶部有一条深色工具条（设置、移动、添加、收起/展开）。
- 胶囊颜色多样（黄、紫、蓝、红），强调快速分组与可扫读性。
- 每个胶囊右端存在圆形动作位（箭头/发送态），形成统一操作入口。

### 2.2 风格关键词

- `Skeuomorphic-lite`（轻拟物）
- `High contrast capsule chips`
- `Floating assistant overlay`
- `Quick capture / thought snippets`

### 2.3 情绪与品牌感

- 轻快、即时、低打断。
- 类似「随手记 + IM 气泡」混合交互。
- 重交互导向而非沉浸阅读。

---

## 3. 信息架构（IA）

### 3.1 页面层级

1. 宿主应用层（不可编辑，仅作为上下文背景）。
2. 半透明遮罩层（降低背景对比，突出浮层）。
3. 胶囊浮层主容器（右侧靠边）。
4. 顶部工具条（全局控制）。
5. 胶囊列表（核心交互对象）。

### 3.2 胶囊项内容模型

每个胶囊推荐字段：

- `id`: 唯一标识
- `text`: 显示文本（1 行，超长省略）
- `colorToken`: 颜色语义（idea/info/task/warn）
- `actionIcon`: 右端动作图标（arrow/send/check）
- `isPinned`: 是否置顶
- `createdAt`: 创建时间（可用于排序，不一定显示）

---

## 4. 布局规范（移动端竖屏）

### 4.1 画布与安全区

- 画布基准：`360 x 640`（可按设备等比适配）。
- 状态栏保留：`24dp`。
- 右侧浮层距离屏幕右边：`8dp`。
- 顶部工具条锚定在浮层上方，距状态栏下缘 `8dp`。

### 4.2 浮层主容器

- 宽度建议：`148dp ~ 172dp`。
- 高度：自适应内容，最大不超过屏幕高的 `78%`。
- 布局方向：纵向。
- 对齐：右上锚定，允许拖拽后记忆位置。

### 4.3 顶部工具条

- 尺寸：高 `32dp`，宽 `132dp`（可随图标数伸缩）。
- 背景：深灰蓝 `#2E3E57`，不透明度 `92%`。
- 圆角：`10dp`。
- 图标尺寸：`14dp`，图标间距 `14dp`。
- 建议图标：设置、拖动、添加、新建、折叠箭头。

### 4.4 胶囊项

- 单项高度：`30dp`（紧凑）或 `34dp`（舒适）。
- 项间距：`6dp`。
- 左右内边距：左 `12dp`，右 `8dp`。
- 圆角：`16dp ~ 17dp`（半高圆角）。
- 文字字号：`13sp`，字重 `500`。
- 文本颜色：白色 `#FFFFFF` 或深灰 `#1F2937`（按背景自动切换）。

### 4.5 右端动作位

- 直径：`20dp`。
- 与文字区间隔：`6dp`。
- 可点击面积：至少 `28dp`（含透明热区）。
- 图标：右箭头/发送/勾选，线宽 `1.75dp`。

---

## 5. 视觉设计 Token（建议）

### 5.1 胶囊颜色集

- `capsule.yellow`: `#F5B942`
- `capsule.purple`: `#9D7CF7`
- `capsule.blue`: `#4DA3FF`
- `capsule.red`: `#FF6B6B`
- `capsule.indigo`: `#5D7CFA`

### 5.2 中性色

- `overlay.scrim`: `#000000` / `45%`
- `toolbar.bg`: `#2E3E57`
- `text.primaryLight`: `#FFFFFF`
- `text.primaryDark`: `#1F2937`

### 5.3 阴影与描边

- 胶囊阴影：`0 2 6 rgba(0,0,0,0.18)`
- 工具条阴影：`0 4 10 rgba(0,0,0,0.24)`
- 胶囊描边：`1dp rgba(255,255,255,0.32)`（可选）

---

## 6. 交互说明

### 6.1 触发与进入

- 触发：长按音量键（或其他入口）后显示浮层。
- 入场动画：
  - 工具条：从右上淡入 + 轻微上移（`120ms`）。
  - 胶囊列表：从右侧 `12dp` 滑入 + 淡入（`160ms`，ease-out）。

### 6.2 单个胶囊交互

- 点击胶囊主体：进入编辑/展开详情。
- 点击右端动作位：快速发送/确认。
- 长按胶囊：出现排序/删除菜单（阶段 2 可做）。

### 6.3 顶部工具条交互

- 设置：打开浮层设置。
- 移动：进入拖拽模式，浮层可在右侧区域上下移动。
- 添加：新建胶囊（空白输入）。
- 收起：折叠为单按钮入口。

### 6.4 关闭与回退

- 点击空白遮罩关闭（可配置）。
- 再次触发热键可切换显示/隐藏。
- 关闭后记忆位置与滚动状态。

---

## 7. 状态设计

### 7.1 胶囊状态

- `default`: 正常显示，文本单行省略。
- `pressed`: 亮度降低 `8%`，阴影减弱。
- `selected`: 外发光或描边增强（`#FFFFFF66`）。
- `disabled`: 不可点击，透明度 `45%`。

### 7.2 浮层状态

- `expanded`: 显示工具条 + 多个胶囊。
- `collapsed`: 仅显示小入口胶囊/悬浮按钮。
- `dragging`: 容器半透明 `85%`，禁用内容点击。

### 7.3 异常状态

- 文本过长：尾部省略号。
- 内容为空：占位文案「输入闪念...」。
- 保存失败：对应胶囊轻抖动 + 错误提示。

---

## 8. AI 原型生成 Prompt（中文）

将以下提示词直接交给 AI 原型工具：

```text
请生成一个移动端悬浮层原型（Android 风格，360x640 画布）。
场景是：用户正在使用一个列表型宿主应用，界面被 45% 黑色遮罩压暗，右侧出现“闪念胶囊”浮层。

要求：
1) 浮层右上锚定，包含一个深灰蓝色工具条（圆角 10dp，高 32dp），内含 5 个线性图标：设置、移动、添加、快捷、收起。
2) 工具条下方为纵向胶囊列表，至少 8 条，胶囊高度 30~34dp，圆角胶囊形，间距 6dp。
3) 胶囊颜色使用高饱和配色：黄、紫、蓝、红、靛蓝；文本单行显示并省略超长。
4) 每条胶囊右端有圆形动作位（20dp），放置右箭头或发送图标。
5) 整体风格轻拟物：胶囊有弱阴影和细描边，工具条有更强阴影。
6) 优先体现“快速记录、低打断、可在其他应用前显示”的产品气质。
7) 输出 3 个状态画面：展开态、拖拽态、收起态。
```

---

## 9. AI 原型生成 Prompt（英文，可用于部分工具）

```text
Create a mobile overlay prototype (Android style, 360x640 canvas).
Context: a host app with a dimmed background (45% black scrim), and a floating "thought capsule" panel anchored on the right side.

Requirements:
- Top toolbar: dark blue-gray, rounded 10dp, 32dp height, with 5 line icons (settings, move, add, quick action, collapse).
- Vertical capsule list below toolbar, at least 8 items, 30-34dp height, 6dp spacing.
- High-contrast capsule colors (yellow, purple, blue, red, indigo), single-line truncated text.
- Each capsule has a 20dp circular action slot on the right (arrow/send icon).
- Visual style: light skeuomorphic, subtle capsule shadow, stronger toolbar shadow.
- Product tone: quick capture, low interruption, floating above other apps.
- Generate 3 screens: expanded, dragging, collapsed.
```

---

## 10. 验收检查清单（给设计/产品）

- 是否保留了「右侧竖向胶囊流 + 顶部工具条」核心结构。
- 是否具备明显前景层级（背景压暗 + 浮层高对比）。
- 胶囊在小屏下是否仍可读（至少显示 8~12 个中文字符）。
- 右端动作位是否可点击（热区 >= 28dp）。
- 展开/收起/拖拽三态是否具备一致视觉语言。

---

## 11. 后续实现建议（面向开发）

- Android 端建议使用统一 `OverlayController` 管理显隐与防重入。
- 胶囊项样式优先 token 化，便于深色模式和主题切换。
- 预留无障碍语义：每条胶囊应具备可读 label 与 action 描述。
- 动画时长尽量控制在 `120ms ~ 180ms`，避免打断前台应用操作节奏。

---

## 12. Figma 变量/组件命名规范（与 Android Token 一一对应）

### 12.1 统一命名原则

- 采用同一语义层级：`领域/组件/属性/状态`。
- 语义优先，不使用视觉词做主键（避免 `blue1`、`radiusBig`）。
- Figma 与 Android 保持同一“语义键”，仅做格式转换。
- 组件内部禁止写死颜色和尺寸，全部引用变量。

### 12.2 命名格式约定

- Figma Variables：`camelCase + / 分组`
  - 示例：`overlay/scrim/default`
- Android Resource：`snake_case`
  - 示例：`md_overlay_scrim_default`
- Android Kotlin 常量（可选）：`PascalCase`
  - 示例：`MdColor.OverlayScrimDefault`

前缀约定：

- `md_` = MindDump 全局前缀（避免与系统/其他模块冲突）。
- `overlay` = 悬浮层域。
- `capsule` = 胶囊组件域。
- `toolbar` = 顶部工具条域。

### 12.3 变量集合拆分（Figma）

建议建立 6 个 Variable Collections：

1. `Color/Primitives`：原始色值（不直接给组件用）。
2. `Color/Semantic`：语义色（组件直接引用）。
3. `Dimension/Size`：宽高、间距、圆角、描边。
4. `Elevation/Shadow`：阴影 token。
5. `Typography`：字号、字重、行高。
6. `Motion`：时长、曲线、位移。

### 12.4 一一映射规则（核心）

映射公式：

- Figma 变量：`<group>/<token>/<state>`
- Android 资源名：`md_<group>_<token>_<state>`

示例：

- `overlay/scrim/default` -> `md_overlay_scrim_default`
- `capsule/bg/yellow` -> `md_capsule_bg_yellow`
- `toolbar/bg/default` -> `md_toolbar_bg_default`
- `capsule/radius/default` -> `md_capsule_radius_default`

### 12.5 颜色 Token 对照表

| Figma Variable | Android `colors.xml` | 用途 |
|---|---|---|
| `overlay/scrim/default` | `md_overlay_scrim_default` | 背景压暗遮罩 |
| `toolbar/bg/default` | `md_toolbar_bg_default` | 顶部工具条背景 |
| `capsule/bg/yellow` | `md_capsule_bg_yellow` | 黄胶囊背景 |
| `capsule/bg/purple` | `md_capsule_bg_purple` | 紫胶囊背景 |
| `capsule/bg/blue` | `md_capsule_bg_blue` | 蓝胶囊背景 |
| `capsule/bg/red` | `md_capsule_bg_red` | 红胶囊背景 |
| `capsule/bg/indigo` | `md_capsule_bg_indigo` | 靛蓝胶囊背景 |
| `text/onColor/default` | `md_text_on_color_default` | 彩色背景上的文本 |
| `text/onDark/default` | `md_text_on_dark_default` | 深色背景上的文本 |
| `stroke/capsule/default` | `md_stroke_capsule_default` | 胶囊细描边 |

### 12.6 尺寸 Token 对照表

| Figma Variable | Android `dimens.xml` | 建议值 |
|---|---|---|
| `toolbar/height/default` | `md_toolbar_height_default` | `32dp` |
| `toolbar/radius/default` | `md_toolbar_radius_default` | `10dp` |
| `capsule/height/compact` | `md_capsule_height_compact` | `30dp` |
| `capsule/height/comfortable` | `md_capsule_height_comfortable` | `34dp` |
| `capsule/radius/default` | `md_capsule_radius_default` | `16dp` |
| `capsule/padding/start` | `md_capsule_padding_start` | `12dp` |
| `capsule/padding/end` | `md_capsule_padding_end` | `8dp` |
| `capsule/gap/vertical` | `md_capsule_gap_vertical` | `6dp` |
| `action/size/default` | `md_action_size_default` | `20dp` |
| `action/hitSlop/default` | `md_action_hit_slop_default` | `28dp` |

### 12.7 字体与动效 Token 对照表

| Figma Variable | Android 对应 | 建议值 |
|---|---|---|
| `type/capsule/label/size` | `md_type_capsule_label_size` | `13sp` |
| `type/capsule/label/weight` | `md_type_capsule_label_weight` | `500` |
| `motion/enter/toolbar/duration` | `md_motion_enter_toolbar_duration` | `120ms` |
| `motion/enter/capsule/duration` | `md_motion_enter_capsule_duration` | `160ms` |
| `motion/enter/capsule/offsetX` | `md_motion_enter_capsule_offset_x` | `12dp` |

### 12.8 Figma 组件命名规范

组件采用：`Component/VariantGroup/Variant`

推荐命名：

- `Overlay/Toolbar`
- `Overlay/CapsuleItem`
- `Overlay/CapsuleList`
- `Overlay/FabCollapsed`

`Overlay/CapsuleItem` 变体轴建议：

- `state`: `default | pressed | selected | disabled`
- `tone`: `yellow | purple | blue | red | indigo`
- `action`: `arrow | send | check`
- `size`: `compact | comfortable`

实例命名规则：

- `CapsuleItem/blue/default/arrow/compact`
- `CapsuleItem/red/selected/check/comfortable`

### 12.9 Android 落地建议（保证一一对应）

- `colors.xml`、`dimens.xml`、`integers.xml` 只存 token，不写业务语义。
- 业务层通过 Theme 扩展映射 token，避免在 View 里散落资源名。
- Jetpack Compose 建议建立 `MindDumpTokens`：
  - `MindDumpTokens.color.overlayScrimDefault` -> `md_overlay_scrim_default`
  - `MindDumpTokens.dimens.capsuleHeightCompact` -> `md_capsule_height_compact`
- 视图层仅引用 `MindDumpTokens`，不直接引用硬编码值。

### 12.10 最小执行清单

- Figma 建立变量集合并按本节命名迁移。
- 完成 `10+` 个核心 token 的设计-开发双向对表。
- Android 建立同名资源并写一个 `TokenPreview` 页面验收。
- 新增 UI 时，若无 token 则先补 token，再做组件。

