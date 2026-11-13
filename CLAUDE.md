> [2026-11-13] 本文档为 6 月架构线历史资料，现行执行基线见 docs/设计/18-两阶段实施计划（多团队）.md 与 docs/设计/ 文档集。

# 项目规则

## 版本管理

本项目**只使用 `jj` (Jujutsu)** 进行版本管理，禁止使用 `git` 命令。

### 常用操作对照

| 意图 | 命令 |
|------|------|
| 查看状态 | `jj log` / `jj status` |
| 查看当前变更 | `jj diff` |
| 创建新变更 | `jj commit` / `jj commit -m "描述"` |
| 编辑 commit message | `jj describe` |
| 废弃当前变更 | `jj abandon` |
| 合并变更 | `jj new <rev1> <rev2>` |
| 推送至远程 | `jj git push` |
| 拉取远程变更 | `jj git fetch` |
| 变基 | `jj rebase -d <destination>` |
| 查看远程分支 | `jj bookmark list` |
| 移动 bookmark | `jj bookmark set <name>` |
| 解决冲突 | `jj resolve` / `jj new <left> <right>` |

### 冲突处理

- 遇到冲突时使用 `jj resolve` 手动解决
- 不要使用 `jj abandon` 丢弃冲突分支 — 应通过 `jj merge` + 手动恢复来修复（参考记忆：jj conflict recovery 2026-05-10）
- 解决完冲突后运行 `jj new` 继续工作

### 工作流

- **优先维护单一时间线**：每次提交后使用 `jj commit` 创建下一个变更，保持线性历史。避免并行分支和 `jj new <rev1> <rev2>` 合并
- 不要直接修改已推送的变更，使用 `jj commit` 创建新变更
- 定期 `jj git fetch` + `jj rebase` 保持同步
- `jj describe` 更新变更描述，`--reset-author` 可重置作者
