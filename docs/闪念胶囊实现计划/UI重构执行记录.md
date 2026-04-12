# UI 重构执行记录

## Batch B0

[DELIVERABLE]
- Batch: B0
- Changed Files:
  - `app/src/main/java/com/example/minddump/feature/capsule/ui/theme/CapsuleUiTokens.kt`
  - `app/src/main/java/com/example/minddump/feature/capsule/ui/components/CapsuleUiComponents.kt`
- Why: 先冻结 Design Tokens 与基础组件，作为 B1/B2 的统一依赖底座，减少样式分叉与硬编码扩散。
- AUTO/OUT:
  - AUTO: 输入框、卡片、录音按钮样式改为集中组件控制。
  - OUT: 页面使用 token 化颜色、形状、尺寸、动效时长与曲线。
- Verification:
  - `./gradlew :app:assembleDebug` ✅
  - `./gradlew :app:lintDebug` ✅
  - `./gradlew :app:testDebugUnitTest` ✅
- Residual Risks: 旧页面（详情/回收站/演示页）仍存在未迁移 token 的样式值，需在后续批次统一。
- Rollback Point: 仅回滚上述两个文件即可恢复到旧 UI token/组件体系。

## Batch B1

[DELIVERABLE]
- Batch: B1
- Changed Files:
  - `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteScreen.kt`
  - `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleQuickInputUi.kt`
  - `app/src/main/java/com/example/minddump/app/navigation/AppNavHost.kt`
  - `app/src/main/java/com/example/minddump/feature/flashnote/ui/FlashNoteOverlayActivity.kt`
  - `app/src/main/res/values/strings.xml`
- Why: 将快速输入区改为胶囊化容器，统一文本与语音输入状态反馈，补充语音不可用恢复动作。
- AUTO/OUT:
  - AUTO: 录音态/禁用态/处理中态由统一按钮状态映射驱动。
  - OUT: 语音不可用时提供“前往设置”恢复入口；保存与错误提示统一状态文案。
- Verification:
  - `./gradlew :app:assembleDebug` ✅
  - `./gradlew :app:lintDebug` ✅
  - `./gradlew :app:testDebugUnitTest` ✅
- Residual Risks: 语音“暂停”态目前由不可用态复用视觉语义，若后续新增真实暂停逻辑需要补 VM 状态。
- Rollback Point: 回滚 B1 相关 5 个文件即可恢复原输入布局与按钮逻辑。

## Batch B2

[DELIVERABLE]
- Batch: B2
- Changed Files:
  - `app/src/main/java/com/example/minddump/feature/flashnote/ui/CapsuleOverlayContent.kt`
  - `app/src/main/java/com/example/minddump/trigger/service/overlay/CapsuleOverlayController.kt`
  - `app/src/main/res/values/strings.xml`
- Why: 对齐 Overlay 面板与主输入页的视觉结构/动效节奏，并补齐错误态恢复按钮（重试）。
- AUTO/OUT:
  - AUTO: Overlay 使用统一胶囊面板与输入组件，边缘滑入动效改为 token 驱动。
  - OUT: 保存失败时可直接点击“重试”，减少死按钮/无反馈体验。
- Verification:
  - `./gradlew :app:assembleDebug` ✅
  - `./gradlew :app:lintDebug` ✅
  - `./gradlew :app:testDebugUnitTest` ✅
- Residual Risks: Service Overlay 权限被系统拒绝时仍依赖外层 fallback toast，UI 内未显示“前往设置”。
- Rollback Point: 回滚 B2 相关 3 个文件即可恢复旧 Overlay 结构与交互。
