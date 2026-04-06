# MindDump 阶段 1 续写执行指南（给 auto）

状态：`可直接执行`

更新时间：`2026-04-06`

适用范围：`阶段 1（辅助功能优先主链路）`

---

## 1. 目标与执行边界

### 1.1 总目标

在现有骨架代码基础上，由 auto 连续补齐阶段 1 所需逻辑，达成以下可验收结果：

1. 长按音量下键稳定单次触发（短按不触发，误触发可控）。
2. `volume_key/tile/notification` 统一进入同一输入容器。
3. 设置页可联动辅助功能状态并提供授权引导。
4. 主链路不可用时可通过降级入口进入输入容器。

### 1.2 执行边界

- 只处理阶段 1 范围，不实现录音/ASR。
- 优先“可运行、可回归”，避免过早优化。
- 不重构无关模块，不修改主题体系（沿用 Material 3）。
- 修改路径限制在 `app/src/...` 与指定文档目录。

---

## 2. 当前代码基线（已存在）

以下骨架文件已存在，auto 需要在这些文件上补充实现：

- `app/src/main/java/com/example/minddump/core/model/TriggerEvent.kt`
- `app/src/main/java/com/example/minddump/core/model/CaptureIntent.kt`
- `app/src/main/java/com/example/minddump/core/model/CaptureResult.kt`
- `app/src/main/java/com/example/minddump/core/common/error/ErrorCode.kt`
- `app/src/main/java/com/example/minddump/trigger/domain/TriggerManager.kt`
- `app/src/main/java/com/example/minddump/trigger/domain/TriggerRouter.kt`
- `app/src/main/java/com/example/minddump/trigger/data/VolumeKeyTriggerManager.kt`
- `app/src/main/java/com/example/minddump/trigger/data/TriggerRouterImpl.kt`
- `app/src/main/java/com/example/minddump/trigger/service/VolumeKeyAccessibilityService.kt`
- `app/src/main/java/com/example/minddump/trigger/service/AccessibilityEventBridge.kt`
- `app/src/main/java/com/example/minddump/trigger/service/FallbackTileService.kt`
- `app/src/main/java/com/example/minddump/trigger/service/TriggerNotificationEntry.kt`
- `app/src/main/java/com/example/minddump/settings/TriggerSettingsStore.kt`
- `app/src/main/java/com/example/minddump/settings/AccessibilityStatusChecker.kt`
- `app/src/main/java/com/example/minddump/settings/ui/TriggerSettingsScreen.kt`
- `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
- `app/src/main/java/com/example/minddump/app/navigation/AppNavHost.kt`
- `app/src/main/java/com/example/minddump/MainActivity.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/res/xml/volume_key_accessibility_service.xml`
- `app/src/test/java/com/example/minddump/trigger/data/VolumeKeyTriggerManagerTest.kt`
- `app/src/androidTest/java/com/example/minddump/trigger/service/VolumeKeyAccessibilityServiceTest.kt`

---

## 3. 执行方式

建议按 D1 -> D5 逐段执行。每完成一个 D，必须输出：

1. 修改文件清单
2. 实现点说明
3. 测试结果（或无法执行原因）
4. 未决风险

---

## 4. 分阶段任务清单（D1~D5）

## D1：状态机与触发协议收口

### 输入

- `VolumeKeyTriggerManager.kt`
- `TriggerManager.kt`
- `VolumeKeyTriggerManagerTest.kt`

### 任务

- 完善状态机转换规则：`Idle -> Pressing -> Triggered/Cancelled -> Idle`。
- 增加长按阈值判定与防重复触发锁。
- 补齐单测：短按不触发、长按触发一次、重复 down 不重复触发、临界值 650ms。

### 输出验收

- 单测通过。
- 状态机分支可读且可维护（必要处加简短注释）。

---

## D2：统一路由与输入容器增强

### 输入

- `TriggerRouterImpl.kt`
- `AppNavHost.kt`
- `FlashNoteScreen.kt`
- `MainActivity.kt`

### 任务

- 路由 source 映射容错（非法 source 兜底）。
- 导航防重（同 traceId 不重复导航）。
- `FlashNoteScreen` 增加自动聚焦、保存中状态、失败保留输入。
- 统一处理冷启动和热启动入口 intent。

### 输出验收

- 三入口均能进入输入容器。
- 保存成功/失败反馈符合文档预期。

---

## D3：设置页与 DataStore 行为补齐

### 输入

- `TriggerSettingsStore.kt`
- `AccessibilityStatusChecker.kt`
- `TriggerSettingsScreen.kt`
- `AppNavHost.kt`

### 任务

- 阈值范围强制约束在 `500..800ms`。
- 设置读写异常保护。
- 开关联动 slider 可用性。
- 开启但未授权时显示引导卡片并可跳系统辅助功能设置。
- 返回应用时刷新辅助功能状态。

### 输出验收

- 重启后设置持久化。
- 权限引导链路可达且状态正确刷新。

---

## D4：辅助功能服务与降级入口强化

### 输入

- `VolumeKeyAccessibilityService.kt`
- `AccessibilityEventBridge.kt`
- `FallbackTileService.kt`
- `TriggerNotificationEntry.kt`
- `AndroidManifest.xml`
- `volume_key_accessibility_service.xml`

### 任务

- 服务内按键事件过滤与异常保护。
- 事件桥接背压策略明确（避免高频事件导致异常）。
- 通知 action 至少包含：`立即记录`、`进入设置`。
- Android 13+ 通知权限缺失时做降级处理，不崩溃。

### 输出验收

- 主链路不可用时，tile/通知入口仍可达输入容器。
- 服务运行稳定，无明显崩溃点。

---

## D5：联调、回归与交付文档收口

### 输入

- `VolumeKeyTriggerManagerTest.kt`
- `VolumeKeyAccessibilityServiceTest.kt`
- `docs/验收用例清单.md`
- `docs/一阶段代码实现计划与UI样式说明.md`

### 任务

- 按 AC-001 / AC-003 / AC-005（降级语义）补最小回归验证记录。
- 更新验收文档中的执行结果、阻断项、残留风险。
- 产出《阶段 1 冒烟报告》草稿。

### 输出验收

- 可演示主链路 + 降级链路。
- 文档可支撑阶段评审。

---

## 5. 给 auto 的统一执行约束（必须遵守）

1. 每次只完成一个 D，不跨阶段混改。
2. 每个 D 结束必须先跑测试/检查，再进入下个 D。
3. 仅在必要时新增文件，优先补全现有骨架。
4. 不删除已存在的业务文件，不改包结构。
5. 代码注释保持简洁，避免“解释型废话注释”。

---

## 6. 可复制 Prompt 模板（直接给 auto）

### 模板 A（通用）

```text
你现在是 MindDump Android 项目的实现助手，请在不修改阶段边界的前提下完成“阶段 1 续写”。

执行规则：
1) 仅完成当前指定阶段任务（D1/D2/D3/D4/D5）。
2) 修改前先阅读相关文件并说明你的实现计划（简短）。
3) 实现后输出：
   - 修改文件清单
   - 关键实现点
   - 测试/检查结果
   - 风险与后续建议
4) 不重构无关代码，不引入录音/ASR，不扩展到 v1.1 范围。

当前要执行阶段：{Dx}
阶段任务说明：{粘贴本指南中对应 D 的任务段}
```

### 模板 B（连续执行）

```text
请按 D1 -> D5 顺序执行，每次只完成一个阶段并等待我确认后再继续下一阶段。
每个阶段结束后必须输出“可验收结果”，格式如下：

【阶段】Dx
【修改文件】
【实现点】
【验证结果】
【风险与阻断】
【建议下一步】
```

---

## 7. 人工验收快捷清单（给你自己）

- 设置页开关、阈值、授权引导是否完整可操作。
- 长按触发是否单次、短按是否不触发。
- 三入口是否都能进入同一输入容器。
- 主链路不可用时降级入口是否可达。
- 文档是否同步记录验证结论。

---

如果后续需要阶段 2，同样沿用本模板生成 `阶段2续写执行指南`，保持“范围、任务、验收、Prompt 模板”四段结构一致。
