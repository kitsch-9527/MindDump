---
name: 主页条目样式与置顶收藏
overview: 将主页条目改造成与截图一致的视觉结构（重点一比一还原左侧样式），并落地图钉/星标完整功能（含存储、排序、交互与测试），同时按你确认的时间文案规则统一显示。
todos:
  - id: schema-pin-star
    content: 为胶囊数据新增 isPinned/isStarred 字段（不做历史迁移兼容，按直接实现路径）
    status: pending
  - id: dao-sort-update
    content: DAO 查询改为置顶优先排序并提供 pin/star 更新语句
    status: pending
  - id: repo-domain-map
    content: Repository 与 FlashNoteItem 映射新增字段并暴露 toggle 接口
    status: pending
  - id: vm-events
    content: ViewModel 增加图钉/星标点击事件处理与状态刷新
    status: pending
  - id: home-row-redesign
    content: 主页条目 UI 按截图重排并实现时间文案规则
    status: pending
  - id: interaction-regression
    content: 校验图标点击与行点击/左滑删除无冲突
    status: pending
  - id: tests-update
    content: 补充排序、持久化、时间文案与 UI 交互测试
    status: pending
isProject: false
---

# 主页条目改造计划

## 目标
- 主页条目 UI 对齐截图：上方时间行、分割线、主标题、右上角图钉/星标、右侧附件图标区域。
- 左侧样式按截图一比一还原（结构、比例、留白、明暗层级一致）。
- 图钉/星标实现完整功能：可切换、可持久化、重启后保留。
- 置顶排序规则：`置顶优先`，其余按更新时间倒序。
- 时间文案规则：今天/昨天显示相对日期 + `HH:mm`，其他日期显示 `yyyy-MM-dd HH:mm`。

## 实施范围
- 主页列表与行组件：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteListScreen.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteListScreen.kt)
- 领域模型：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/domain/FlashNoteItem.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/domain/FlashNoteItem.kt)
- 持久化实体：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/capsule/data/local/FlashCapsuleEntity.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/capsule/data/local/FlashCapsuleEntity.kt)
- DAO 与查询排序：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/capsule/data/local/FlashCapsuleDao.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/capsule/data/local/FlashCapsuleDao.kt)
- Repository 映射与更新接口：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/capsule/data/CapsuleRepository.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/capsule/data/CapsuleRepository.kt)
- ViewModel 事件与状态流：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteViewModel.kt)
- 数据库版本升级（若当前 schema 需加列）：[/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/data/local/MindDumpDatabase.kt](/Users/kitsch/code/MindDump/app/src/main/java/com/example/minddump/feature/flashnote/data/local/MindDumpDatabase.kt)
- 文案资源（可访问性/状态描述）：[/Users/kitsch/code/MindDump/app/src/main/res/values/strings.xml](/Users/kitsch/code/MindDump/app/src/main/res/values/strings.xml)
- 测试补齐：[/Users/kitsch/code/MindDump/app/src/test/java/com/example/minddump/feature/flashnote/ui](/Users/kitsch/code/MindDump/app/src/test/java/com/example/minddump/feature/flashnote/ui) 与相关 AndroidTest

## 设计决策落地
- 新增字段：`isPinned`、`isStarred`（默认 `false`）。
- 数据实现策略：不考虑历史数据迁移，直接按当前代码版本实现新字段与新能力。
- 排序：SQL 层优先 `isPinned DESC`，再 `updatedAt DESC`。
- 图钉点击：切换 `isPinned`。
- 星标点击：切换 `isStarred`。
- 条目点击（打开详情）与左滑删除行为保持不变，不被图标点击误触发。

## 条目样式实现规格（以 HTML 样例为真源）
- 以 `docs/home-row-sample.html` 为视觉规范的唯一真源（优先级高于“截图目测调参”）。

### 条目结构（2 列 3 行）
- `leftGutter(34dp)` + `content`。
- `content` 内部为 2 列 3 行：时间/操作、分割线、标题/附件区（无附件时附件区隐藏且布局不塌陷）。

### 左侧 leftGutter（固定）
- 宽 `34.dp`，同卡片高度。
- 右侧 `1.dp` 分割线只在上下留白之间可见（HTML：top/bottom 各 `14px`），不要贯穿全高。

### 左侧 leftClip（回形针：只显示右 1/3）
- **关键点**：不是 `9×30` 的色条，而是“回形针本体约 `132×46`，通过裁切窗口只露出右 `1/3`（约 `44`）”的外溢效果。
- 需保持：卡片左侧外溢、垂直居中、绘制层级在卡片之上、不参与点击、具备高光+投影的双层阴影观感。

## 分阶段步骤
1. 数据层补列（直接实现）：实体、DAO、数据库版本与 Repository 映射贯通，不做历史迁移兼容分支。
2. 业务层补能力：ViewModel 增加 pin/star toggle intent 与调用链。
3. UI 对齐截图：重构 `FlashNoteListRow` 结构与间距、图标区布局、时间文案格式，并按“左侧样式 1:1 规格”实现。
4. 交互防冲突：图标点击与行点击手势隔离，确保 swipe/delete 逻辑不回归。
5. 测试与回归：补充排序、toggle 持久化、时间文案、左侧样式比对点、可访问性描述与列表交互回归。

## 验收标准
- 视觉上与截图结构一致（顶部时间、分割线、主标题、右上角双图标、右侧附件区）。
- 左侧样式与截图一致（左栏宽度感、外溢夹条位置、层级明暗、整体节奏）。
- 图钉/星标切换后立即生效，重启应用后状态不丢失。
- 置顶条目始终排在前面；非置顶条目保持原有时间倒序。
- 今天/昨天/其他日期文案规则准确。
- 现有功能不退化：打开详情、删除、筛选、附件标识正常。

## 风险与控制
- 手势冲突风险：图标点击区域显式消费事件，避免触发行点击/滑动误操作。
- 排序回归风险：用单测固定“置顶 + 时间”组合样例，避免后续改动破坏规则。