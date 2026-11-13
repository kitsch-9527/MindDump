> [2026-11-13] 本文档为 6 月架构线历史资料，现行执行基线见 docs/设计/18-两阶段实施计划（多团队）.md 与 docs/设计/ 文档集。

# MindDump 交付报告

> 生成日期: 2026-05-12
> 依据: `docs/` 9 个需求文档 + `IMPLEMENTATION_PLAN.md`

## 已完成的阶段

| 阶段 | 名称 | 变更 | 提交 |
|------|------|------|------|
| 1 | 数据模型与数据库层 | 已存在于代码库，验证通过 | — |
| 2 | 卡片 CRUD 基础操作 | WebBridge: listActiveCapsules + mapCapsuleType | `0a4cbe04` |
| 3 | 媒体附件与待办项 | WebBridge: addMedia, removeMedia, replaceTodoItems, toggleTodoDone | `ede20848` |
| 4 | 配置页完整实现 | Settings UI: 权限管理 + 触发键Select + 录音延迟Slider + 条件灰显 | `55680ee5` |
| 5 | 音量键快速捕获 | AccessibilityService: 直接路由到 FlashNoteOverlayActivity | `2ad35c96` |
| 6 | 回收站 | WebBridge + Trash UI #/trash | `26937e75` |
| 7 | FNS 同步集成 | 冲突检测 + tag映射 + 附件remotePath + WebSocket拦截器 | `f1d4b1fb` |
| 8 | Obsidian 卡片对齐 | **跳过** — 插件目录不在本项目 | — |
| 9 | 语音输入 | Sherpa-ONNX 离线语音 + 波形组件 + WebBridge | `25fe1130` |

## 架构决策

| 决策 | 理由 |
|------|------|
| DataStore Preferences 替代 Room 存储设置 | 设置是扁平键值对，不适合 Room 实体建模 |
| 逐 block 冲突检测而非远程全量覆盖 | 保护本地未同步编辑，避免数据丢失 |
| 附件与正文严格分离 | content 字段不包含路径，通过 media 表关联 |
| WebSocket 扩展头清理拦截器 | 解决反向代理下 WebSocket 握手失败 |

## 未完成项

| 项 | 原因 | 建议 |
|----|------|------|
| Obsidian 插件改造 | 插件目录 `obsidian-minddump-plugin/` 不在本项目 | 单独仓库实施 |
| Phase 1 TriggerSettings 迁移验证 | 旧 Room 表代码已清理但迁移脚本未测试 | 首次安装/升级时确认 fallbackToDestructiveMigration 行为 |

## 变更统计

- 修改源文件: 10+ 个（WebBridge, Settings UI, CapsuleRepository, FnsSyncOrchestrator 等）
- 新增源文件: 2 个（SherpaOnnxModelInstaller, FnsWebSocketSecExtensionsSanitizerInterceptor）
- 新增测试: 20+ 个
- 构建状态: `assembleDebug` 通过
