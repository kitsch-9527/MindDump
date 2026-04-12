# UI 重构测试报告

## 测试范围

- 批次：B0 / B1 / B2
- 目标：验证 Token/组件底座、快速输入胶囊化、Overlay 对齐改造未破坏编译与基础质量门禁。

## 环境信息

- 项目：MindDump Android
- 日期：2026-04-12
- 命令执行目录：项目根目录

## 自动化验证

1. `./gradlew :app:assembleDebug`  
   - 结果：通过
2. `./gradlew :app:lintDebug`  
   - 结果：通过（生成 `app/build/reports/lint-results-debug.html`）
3. `./gradlew :app:testDebugUnitTest`  
   - 结果：通过

## 功能点检查清单（代码层）

- [x] 快速输入使用统一 `CapsuleInputBar`。
- [x] 录音按钮状态收敛为统一组件 `CapsuleRecordButton`。
- [x] Overlay 与主输入页统一 token 化颜色/形状/文案反馈。
- [x] 保存失败路径支持重试操作。
- [x] 语音不可用路径提供“前往设置”恢复入口（Activity 与普通页面）。

## 未覆盖项与风险

- 未执行 `connectedDebugAndroidTest`（本轮为代码与门禁验证）。
- 未进行真实设备语音权限全机型回归，建议后续补充手工回归矩阵。
- 详情页/回收站仍待进入 B4 批次统一视觉 token。
