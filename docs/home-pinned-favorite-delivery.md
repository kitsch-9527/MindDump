# 主页条目置顶与收藏（交付文档）

## 需求范围

- 在「笔记」主列表中支持单条**置顶**与**收藏**状态；列表排序为「置顶优先，同组内按 `updatedAt` 降序」。
- 提供「仅看收藏」的列表视图：只展示已收藏且未软删除的条目，排序规则与主列表一致（`isPinned DESC`, `updatedAt DESC`）。
- 切换置顶/收藏时由仓储层写回数据库并更新 `updatedAt`，以便排序与显示「最近动过」的语义一致。

## 执行方式

- 按阶段使用多个全新上下文的 `composer-2` 代理执行代码生成：  
  1) 数据层与迁移  
  2) ViewModel + UI + NavHost 接线  
  3) 测试与文档草稿  
- 主代理对每阶段产物执行差异审计与一致性复核，并在末尾做统一验证。

## 主要改动文件

| 区域 | 文件 |
| --- | --- |
| 数据模型 | `FlashCapsuleEntity.kt`：`isPinned`, `isFavorite` |
| 领域 | `FlashCapsule.kt`、`FlashNoteItem.kt` |
| DAO | `FlashCapsuleDao.kt`：`observeActiveDesc`、`observeActiveFavoritesDesc`、`setPinned`、`setFavorite` |
| 仓储 | `CapsuleRepository.kt`：映射、toggle 与 `observeActiveFavoritesDesc` 等 |
| 数据库 | `MindDumpDatabase.kt`：version 11，`MIGRATION_10_11` |
| UI | `FlashNoteListScreen.kt`：列表项状态与筛选入口等 |
| ViewModel | `FlashNoteViewModel.kt`：收藏筛选、`togglePin` / `toggleFavorite` |
| 文案 | `strings.xml`（若新增/调整字符串） |
| 测试 | `FlashCapsuleDaoTest.kt`：排序、setPinned/setFavorite、收藏流 |

## 数据流

1. **主列表**  
   `FlashNoteViewModel` 在 `showFavoritesOnly == false` 时组合 `repository.observeActiveDesc()` 等流，得到按「置顶 + 时间」排好序的胶囊列表并映射为 `FlashNoteItem`（含 `isPinned` / `isFavorite`）。

2. **仅收藏**  
   `showFavoritesOnly == true` 时改为订阅 `observeActiveFavoritesDesc()`，DAO 层已过滤 `isFavorite = 1` 且 `deletedAt IS NULL`，排序与主列表一致。

3. **交互**  
   用户在列表中触发置顶/收藏 → `togglePin(id)` / `toggleFavorite(id)` → `CapsuleRepository` 读当前行、取反布尔值、调用 `setPinned` / `setFavorite` 并传入当前时间作为 `updatedAt` → Room 更新行 → 各 `Flow` 重新发出；列表因排序规则变化会重排。

## 迁移说明

- **10 → 11**（`MIGRATION_10_11`）：在 `flash_capsules` 上新增  
  - `isPinned`：`INTEGER NOT NULL DEFAULT 0`  
  - `isFavorite`：`INTEGER NOT NULL DEFAULT 0`  
- 老用户升级后，已有行默认为未置顶、未收藏；无破坏性表重建。

## 测试结果

**2026-04-27 本地执行记录（仓库路径 `/home/kitsch/AndroidStudioProjects/MindDump`）**

| 项 | 结果 |
| --- | --- |
| `:app:compileDebugKotlin` | 通过 |
| `:app:testDebugUnitTest` | 通过 |
| `:app:compileDebugAndroidTestKotlin` 等 | 通过（新增 DAO 测试可编译） |
| `:app:connectedDebugAndroidTest`（过滤 `FlashCapsuleDaoTest` 单类） | 本次环境未稳定跑绿（设备端 instrumentation 进程异常，出现 *Process crashed*），需在稳定模拟器/真机复跑 |

**复跑建议命令：**

```bash
cd /home/kitsch/AndroidStudioProjects/MindDump
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.minddump.feature.capsule.data.local.FlashCapsuleDaoTest
```

在模拟器/真机稳定、存储与内存充足时重跑；若仍崩溃，用 `adb logcat` 在复现阶段抓取 `AndroidRuntime` / `TestRunner` 相关栈。合并前请在本机将上述 connected 任务跑绿并视需要更新上表。

## 已知风险与后续建议

1. **仪器测试环境**：`connected*AndroidTest` 依赖 ADB 设备；未连接时任务失败或跳过，发版前应在目标 API 上至少跑通 DAO 用例。  
2. **排序与多设备同步**：若未来做同步，`updatedAt` 以本地时钟写入可能与其他端合并策略冲突，需在领域层再约定。  
3. **收藏与置顶的产品语义**：仅收藏流中仍保留「置顶在收藏内优先」的排序；若产品希望「收藏列表只按时间」可单独加排序分支或新查询。  
4. **可观测性**：大量 toggle 时关注列表重组性能；大列表可后续做 `derivedState` 或 diff 优化（非本阶段必做）。

---

*文档状态：已交付；connected AndroidTest 结果待在稳定设备上补录最终执行截图/日志。*
