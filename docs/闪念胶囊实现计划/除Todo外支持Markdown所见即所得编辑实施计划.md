# 除 Todo 外支持 Markdown 所见即所得编辑实施计划

## 1. 目标定义

本计划用于落地以下能力：

1. `TODO` 类型保持现状，不支持图文混合与富文本编辑。
2. 其他类型（`RED`、`YELLOW`、`GREEN`、`BLUE`）统一支持 Markdown 所见即所得（WYSIWYG）编辑。
3. 图片在编辑态必须可见（非仅文本引用），支持插入、预览、删除与重排。
4. 保存格式仍为 Markdown，确保可读、可迁移、可扩展。

---

## 2. 范围与约束

### 2.1 本期范围

- 编辑器从“纯文本输入框”升级为“Markdown 所见即所得编辑器”。
- 支持段落、标题、粗体、斜体、引用、列表、代码块（子集即可）。
- 支持图片块在编辑区内联显示。
- 支持从相册选图并插入当前位置。
- 支持自动保存、草稿恢复、历史数据兼容。

### 2.2 不在本期

- TODO 图文支持。
- 云端图片同步。
- 高级排版（表格、脚注、复杂嵌套样式）。
- 图片编辑（裁剪、滤镜、涂鸦）。

---

## 3. 方案总览

采用“**结构化编辑状态 + Markdown 持久化**”双层模型：

1. **编辑态**：ViewModel 维护块级结构（文本块/图片块），UI 所见即所得渲染。
2. **保存态**：统一序列化为 Markdown 写入 `flash_capsules.content`。
3. **媒体态**：图片元数据写入 `capsule_media_items`，Markdown 中通过 `minddump-media://<mediaId>` 引用。

这样可以兼顾编辑体验与数据可维护性，避免直接操作富文本 HTML 带来的复杂度。

## 3.1 编辑组件选型（定版）

为降低自研富文本编辑器成本，编辑组件采用广泛使用的开源包，定版如下：

1. **WYSIWYG 编辑组件**：`compose-rich-editor`（`com.mohamedrejeb.richeditor:richeditor-compose`）  
   GitHub：<https://github.com/MohamedRejeb/compose-rich-editor>
2. **Markdown 解析/渲染**：`multiplatform-markdown-renderer`（`com.mikepenz:multiplatform-markdown-renderer`）  
   GitHub：<https://github.com/mikepenz/multiplatform-markdown-renderer>
3. **图片加载**：`coil-compose`（`io.coil-kt:coil-compose`）  
   GitHub：<https://github.com/coil-kt/coil>

选型原则：

- 社区活跃、维护持续、文档可用；
- 与 Jetpack Compose 兼容；
- 可扩展自定义图片节点与工具栏行为；
- 能稳定输出 Markdown 或可通过适配器转 Markdown。

落地策略：

- 以开源编辑器作为 UI 内核；
- 在项目内封装 `MarkdownWysiwygEditor` 适配层，隔离三方 API；
- 数据层仍严格执行 `minddump-media://<mediaId>` 协议，不被三方实现细节绑定。

---

## 4. 数据模型与持久化设计

## 4.1 数据存储

- `flash_capsules.content`：保存 Markdown 正文。
- `capsule_media_items`：保存图片元数据（`id`、`capsuleId`、`uri`、`mimeType`、`sortOrder` 等）。

## 4.2 Markdown 约定

图片使用标准语法：

```markdown
![图片描述](minddump-media://12345)
```

文本与图片混排示例：

```markdown
今天整理了两个方向：

![白板草图](minddump-media://12345)

- 方向 A：先做最小闭环
- 方向 B：并行验证风险点
```

## 4.3 编辑态结构（建议）

新增编辑模型：

- `EditorBlock.Text(markdownSpan...)`
- `EditorBlock.Image(mediaId, uri, altText, width, height, sortOrder)`

ViewModel 内部仅维护该结构，持久化时再转 Markdown。

---

## 5. 编辑器交互设计（WYSIWYG）

## 5.1 基础交互

1. 输入时即时应用 Markdown 样式（粗体、标题等）并渲染。
2. 光标处插入图片后，编辑器内直接出现图片块，而不是仅显示链接文本。
3. 点击图片块可弹出操作：替换、删除、编辑描述。
4. 支持键盘删除图片块（光标定位在图片块前后时）。

## 5.2 工具栏

- 行内样式：粗体、斜体、删除线、代码。
- 块级样式：标题、引用、无序列表、有序列表、代码块。
- 媒体操作：插入图片。

## 5.3 图片显示规则

- 编辑页图片使用缩略图加载，防止 OOM。
- 图片加载失败显示占位和重试/移除入口。
- 图片块之间支持拖拽排序（可分期，首期至少支持上下移动）。

---

## 6. 模式限制与业务规则

1. 当 `contentMode == TODO`：
   - 不显示 Markdown 工具栏。
   - 不显示图片插入入口。
   - Repository 层禁止图片写入（强约束）。
2. 非 TODO 类型进入 NOTE 编辑模式：
   - 默认启用 WYSIWYG。
   - 若检测到旧纯文本，按普通 Markdown 文本解析展示。
3. 模式切换（NOTE -> TODO）且存在图片时：
   - 弹确认：清空图片并转 TODO，或取消切换。

---

## 7. 技术改造清单

## 7.1 数据层

- 新增/完善 `CapsuleMediaItemEntity` 与 `CapsuleMediaItemDao`。
- `CapsuleRepository` 增加：
  - `appendMediaItems`
  - `replaceMediaItems`
  - `removeMediaItem`
  - `validateMarkdownMediaReferences`
- 确保事务一致性：Markdown 内容与媒体元数据同事务提交。

## 7.2 领域与状态层

- `FlashNoteViewModel` 增加：
  - `editorBlocks: StateFlow<List<EditorBlock>>`
  - `renderedMarkdownPreview`（可选）
  - 图片插入/删除/排序事件
- 自动保存指纹纳入：
  - Markdown 内容 hash
  - 图片 id 与顺序

## 7.3 UI 层

- 将现有纯文本 `CapsuleInputBar` 替换/升级为 `MarkdownWysiwygEditor` 组件。
- 编辑区支持：
  - 富文本样式渲染
  - 图片块内联显示
  - 操作浮层（删除/替换）
- 列表页可选显示首图缩略图增强识别。

## 7.4 依赖与封装层

- `app/build.gradle.kts` 新增：
  - `implementation("com.mohamedrejeb.richeditor:richeditor-compose:<latest>")`
  - `implementation("com.mikepenz:multiplatform-markdown-renderer:<latest>")`
  - `implementation("io.coil-kt:coil-compose:<latest>")`
- 依赖来源（GitHub）：
  - `compose-rich-editor`：<https://github.com/MohamedRejeb/compose-rich-editor>
  - `multiplatform-markdown-renderer`：<https://github.com/mikepenz/multiplatform-markdown-renderer>
  - `coil`：<https://github.com/coil-kt/coil>
- 新增封装组件：
  - `MarkdownWysiwygEditor`：统一暴露编辑状态、工具栏事件、图片插入回调；
  - `MarkdownMediaAdapter`：负责 `EditorState <-> Markdown` 转换；
  - `MarkdownMediaImage`：统一图片加载/占位/错误态展示。
- 约束：
  - 业务层不直接依赖三方编辑器对象；
  - 三方升级仅改封装层，避免全项目联动修改。

---

## 8. 分阶段实施计划

## 8.0 AI 执行编排（多 Auto Agent + Premium 监督）

为提升交付速度并控制质量，本计划按阶段采用“多 Agent 生产 + 高阶 Agent 审查”机制：

1. **每个 Phase 使用全新上下文**：进入下一阶段前清空执行上下文，仅保留该阶段所需输入（目标、约束、接口、验收标准、上一阶段结论）。
2. **多 Auto Agent 并行生成代码**：同一 Phase 至少拆分为 2-3 个并行子任务（数据层/UI/测试或适配层），各自独立产出分支补丁或 PR 草稿。
3. **Premium Agent 统一监督与代码审查**：对并行产物执行架构一致性检查、边界条件审查、回归风险评估，并给出“通过/退回修改”结论。
4. **阶段门禁后再进入下一 Phase**：未通过审查不得串行推进，避免缺陷跨阶段扩散。

### 8.0.1 标准阶段流转（每个 Phase 固定执行）

1. **输入整理（新上下文）**  
   - 输入包仅包含：本阶段任务清单、接口契约、相关代码路径、验收项、回归范围。  
   - 明确排除与本阶段无关的信息，降低上下文污染。
2. **并行实现（Auto Agents）**  
   - Agent A：主功能实现。  
   - Agent B：测试与边界补强。  
   - Agent C（可选）：重构/性能/可维护性优化。  
3. **合并前审查（Premium Agent）**  
   - 审查维度：功能正确性、数据一致性、异常路径、性能与内存、可测试性。  
   - 输出审查结论与必须修改项（blocking issues）。
4. **回归与验收**  
   - 通过自动化测试与手工关键路径验证后，才标记该阶段完成。  
   - 归档阶段结论，供下一阶段作为唯一历史输入。

### 8.0.2 协作约束

- Auto Agent 不直接修改最终主线分支，只提交候选变更。
- Premium Agent 不直接大规模重写功能代码，职责是监督、审查、收口标准。
- 所有阶段必须保留“实现说明 + 风险清单 + 测试记录”三件套。

## Phase 1：底座与兼容（1-2 天）

- 完成数据层接口与事务改造。
- 完成 Markdown <-> 编辑块结构转换器。
- 完成 TODO 禁图强校验。
- 采用多 Agent 分工：数据事务、转换器、规则校验分别并行推进。
- Premium Agent 对数据库一致性与兼容性回归做阻断式审查。

**验收**：
- 数据可正确保存与恢复。
- TODO 模式写图请求必失败。
- 审查结论为“通过”，无 blocking issues。

## Phase 2：编辑器 MVP（2-3 天）

- 接入 `compose-rich-editor` 并完成 `MarkdownWysiwygEditor` 封装。
- 完成 WYSIWYG 文本样式编辑。
- 完成图片插入后编辑内联显示。
- 完成删除与基础重排能力。
- 采用多 Agent 分工：编辑器封装、图片节点能力、交互事件处理并行实现。
- Premium Agent 重点审查 UI 状态一致性、序列化正确性与可维护性。

**验收**：
- 编辑中可见图片，保存后重进仍正确。
- 文本样式与 Markdown 序列化一致。
- 审查结论为“通过”，关键交互无回归风险。

## Phase 3：自动保存与交互收口（1-2 天）

- 接入 Overlay 自动保存链路。
- 增加模式切换保护（含图片时转 TODO 的确认流程）。
- 完成异常态（URI 失效、加载失败）处理。
- 采用多 Agent 分工：保存链路、模式切换保护、异常态处理并行落地。
- Premium Agent 重点审查并发写入冲突、状态机完整性与降级策略。

**验收**：
- 自动保存覆盖图文变化。
- 异常图片有明确降级与清理路径。
- 审查结论为“通过”，冲突与异常路径覆盖充分。

## Phase 4：测试与性能优化（1-2 天）

- 补齐单测、ViewModel 测试、关键 UI 用例。
- 优化缩略图加载策略与防抖保存。
- 文案与埋点收口。
- 采用多 Agent 分工：测试补齐、性能优化、埋点与可观测性并行执行。
- Premium Agent 进行最终质量门禁审查并出具发布建议。

**验收**：
- 关键路径回归通过。
- 无明显卡顿、无主线程阻塞。
- 审查结论为“通过”，满足发布门槛。

---

## 9. 测试计划

## 9.1 单元测试

1. Markdown 与编辑块双向转换一致性。
2. 图片引用 id 与媒体表一致性校验。
3. TODO 模式禁止图片写入。

## 9.2 ViewModel 测试

1. 插入图片后编辑状态正确更新。
2. 删除图片后 Markdown 与媒体状态同步。
3. 图文变更触发自动保存。

## 9.3 UI 测试

1. 图片插入后在编辑区可见。
2. 样式按钮可正确作用于选中文本。
3. 图片加载失败占位与移除动作可用。

---

## 10. 风险与应对

1. **富文本编辑复杂度高**：先做 Markdown 子集，避免一次性支持全部语法。
2. **图片引用脏数据风险**：保存前做引用校验，失败阻断提交。
3. **性能风险（大图）**：统一缩略图请求与尺寸限制。
4. **自动保存冲突**：图文统一进入同一防抖保存通道。

---

## 11. 验收标准（DoD）

1. 除 TODO 外类型均可在同一编辑器内进行 Markdown 所见即所得编辑。
2. 图片在编辑态可见且可操作（插入/删除/基础排序）。
3. 持久化后可正确恢复样式与图片位置。
4. TODO 模式保持纯文本清单，不出现图片入口。
5. 自动保存覆盖图文混排变更并通过回归测试。

---

## 12. 可直接复制执行的 Agent Prompt 模板（全阶段）

以下模板按“**每阶段新上下文** + **多 Auto Agent 并行** + **Premium Agent 监督审查**”设计，可直接复制到 Agent 对话中执行。

使用方式：

1. 先执行“0. 总控 Coordinator Prompt”。
2. 每个 Phase 按顺序执行：先并行跑 Auto Agents，再跑 Premium 审查。
3. 审查未通过则按审查意见返工，直到通过再进入下一阶段。

### 12.1 0. 总控 Coordinator Prompt

```text
你是本项目的执行协调 Agent（Coordinator）。

目标：
- 按《除 Todo 外支持 Markdown 所见即所得编辑实施计划》推进 Phase 1 -> Phase 4。
- 严格执行：每个 Phase 使用新上下文；多 Auto Agent 并行开发；Premium Agent 统一监督和代码审查。

全局约束：
- 不修改 TODO 类型的既有行为（TODO 不支持图文）。
- 非 TODO 类型支持 Markdown 所见即所得编辑，图片编辑态可见。
- 持久化格式仍为 Markdown，图片引用使用 minddump-media://<mediaId>。
- 每个 Phase 完成后必须产出：
  1) 变更摘要
  2) 风险清单
  3) 测试记录

执行策略：
- 每个 Phase 开始前重置上下文，只注入当前阶段必需信息。
- 每个 Phase 至少启动 2 个 Auto Agent 并行（功能实现 + 测试补强），可选第 3 个（重构/性能）。
- 并行结果合并前必须经过 Premium Agent 审查。
- Premium 判定不通过时，不得进入下一阶段。

输出要求：
- 先给出本次执行计划（Phase、并行分工、审查门禁）。
- 然后按顺序触发各 Phase。
- 每个 Phase 结束输出“通过/不通过”和阻断项（如有）。
```

### 12.2 Phase 1 Auto Agent Prompt（底座与兼容）

```text
你是 Auto Agent A（Phase 1：底座与兼容）。

阶段目标：
1) 完成数据层接口与事务改造（Markdown 内容与媒体元数据同事务提交）。
2) 完成 Markdown <-> 编辑块结构转换器。
3) 完成 TODO 禁图强校验。

上下文边界（仅本阶段）：
- 只关注数据层、转换器、规则校验。
- 不做 UI 富文本展示和复杂交互。

实现要求：
- 优先复用现有 Repository/DAO 风格，保持接口一致性。
- 为 TODO 禁图规则添加硬校验（Repository 层必须拦截）。
- 转换器保证双向可逆和异常输入安全处理。

测试要求：
- 补齐单测：转换一致性、媒体引用一致性、TODO 禁图校验。

输出：
1) 代码修改清单（文件路径 + 改动目的）
2) 风险点
3) 测试结果
```

```text
你是 Auto Agent B（Phase 1：测试与边界补强）。

任务：
- 在不重做主功能的前提下，补齐 Phase 1 的测试和边界情况。
- 聚焦异常输入、事务一致性、历史数据兼容。

重点检查：
- Markdown 中无效 mediaId 的处理策略是否明确。
- 事务失败是否会出现 Markdown 与媒体表不一致。
- TODO 模式下所有图片写入路径是否均被阻断。

输出：
1) 新增/改进的测试点
2) 发现的问题与修复建议
3) 可直接合并的补丁说明
```

### 12.3 Phase 1 Premium 审查 Prompt

```text
你是 Premium Agent Reviewer（Phase 1）。

审查目标：
- 审查 Auto Agent 产物是否满足 Phase 1 验收：
  1) 数据可正确保存与恢复
  2) TODO 模式写图请求必失败

审查维度：
- 架构一致性：是否符合现有分层约束
- 数据一致性：事务边界是否可靠
- 兼容性：旧数据迁移/读取是否安全
- 可测试性：关键路径是否有自动化测试覆盖

输出格式：
- 结论：通过 / 不通过
- Blocking Issues（阻断问题，逐条）
- Non-blocking Suggestions（可选优化）
- 合并建议（可合并 / 需返工）
```

### 12.4 Phase 2 Auto Agent Prompt（编辑器 MVP）

```text
你是 Auto Agent A（Phase 2：编辑器 MVP）。

阶段目标：
1) 接入 compose-rich-editor 并完成 MarkdownWysiwygEditor 封装。
2) 完成 WYSIWYG 文本样式编辑。
3) 完成图片插入后编辑区内联显示。
4) 完成删除与基础重排能力。

上下文边界（仅本阶段）：
- 只做编辑器 MVP 能力，不做自动保存收口。
- 数据协议继续使用 minddump-media://<mediaId>。

实现要求：
- 业务层不直接依赖三方编辑器对象，统一走封装层。
- 图片节点须有加载中/失败占位策略。
- 保持与现有输入流程兼容，避免破坏 TODO 流程。

输出：
1) 关键实现点
2) 影响文件列表
3) 已验证功能清单
```

```text
你是 Auto Agent B（Phase 2：交互与序列化一致性补强）。

任务：
- 验证并修复“所见即所得状态”和“Markdown 序列化结果”之间的不一致问题。
- 强化图片插入、删除、重排后的状态同步。

重点检查：
- 样式切换后 Markdown 输出是否准确。
- 图片操作后 media 引用是否与顺序一致。
- 重进编辑器后是否可正确还原。

输出：
1) 修复项
2) 新增测试或回归用例
3) 残余风险
```

### 12.5 Phase 2 Premium 审查 Prompt

```text
你是 Premium Agent Reviewer（Phase 2）。

审查目标：
- 审查是否满足 Phase 2 验收：
  1) 编辑中可见图片，保存后重进仍正确
  2) 文本样式与 Markdown 序列化一致

审查维度：
- UI 状态一致性
- 序列化/反序列化正确性
- 组件封装质量（是否隔离第三方）
- 可维护性与后续扩展成本

输出格式：
- 结论：通过 / 不通过
- Blocking Issues
- 回归风险提示
- 合并建议
```

### 12.6 Phase 3 Auto Agent Prompt（自动保存与交互收口）

```text
你是 Auto Agent A（Phase 3：自动保存与交互收口）。

阶段目标：
1) 接入 Overlay 自动保存链路。
2) 增加模式切换保护（含图片时转 TODO 的确认流程）。
3) 完成异常态（URI 失效、加载失败）处理。

上下文边界（仅本阶段）：
- 不重做 Phase 2 核心编辑能力。
- 聚焦保存链路、状态机与异常降级。

实现要求：
- 自动保存覆盖图文变化（文本 + 图片顺序 + 图片引用）。
- 模式切换保护流程可中断且可回退。
- 异常态提供可操作降级路径（重试/移除/提示）。

输出：
1) 链路改造说明
2) 并发与冲突处理策略
3) 测试结果
```

```text
你是 Auto Agent B（Phase 3：并发冲突与异常路径补强）。

任务：
- 强化并发写入和异常输入下的稳定性。
- 优先覆盖自动保存防抖、重复提交、URI 失效恢复。

重点检查：
- 短时间高频编辑时是否丢数据。
- 保存失败重试是否会破坏状态一致性。
- 模式切换取消后状态是否完整回滚。

输出：
1) 风险修复项
2) 测试补充项
3) 仍需关注的问题
```

### 12.7 Phase 3 Premium 审查 Prompt

```text
你是 Premium Agent Reviewer（Phase 3）。

审查目标：
- 审查是否满足 Phase 3 验收：
  1) 自动保存覆盖图文变化
  2) 异常图片有明确降级与清理路径

审查维度：
- 并发写入冲突
- 状态机完整性
- 异常恢复路径可靠性
- 用户可感知失败处理体验

输出格式：
- 结论：通过 / 不通过
- Blocking Issues
- 必补测试清单
- 合并建议
```

### 12.8 Phase 4 Auto Agent Prompt（测试与性能优化）

```text
你是 Auto Agent A（Phase 4：测试与性能优化）。

阶段目标：
1) 补齐单测、ViewModel 测试、关键 UI 用例。
2) 优化缩略图加载策略与防抖保存。
3) 完成文案与埋点收口。

上下文边界（仅本阶段）：
- 不新增大功能，只做质量收口与性能优化。

实现要求：
- 优先修复高频路径性能问题（编辑输入、图片加载、自动保存）。
- 测试优先覆盖关键路径和历史高风险点。
- 埋点命名统一、可观测字段完整。

输出：
1) 测试覆盖清单
2) 性能优化项（含前后对比）
3) 发布前风险清单
```

```text
你是 Auto Agent B（Phase 4：回归与发布门禁补强）。

任务：
- 对核心链路执行回归验证，补齐缺失测试。
- 校验发布门禁所需证据是否完整。

重点检查：
- 图文编辑 -> 保存 -> 重进 -> 再编辑链路稳定。
- TODO 模式约束未被回归破坏。
- 主线程无明显阻塞，交互无明显卡顿。

输出：
1) 回归结果
2) 未关闭风险
3) 发布建议
```

### 12.9 Phase 4 Premium 审查 Prompt

```text
你是 Premium Agent Reviewer（Phase 4，最终门禁）。

审查目标：
- 审查是否满足 Phase 4 验收：
  1) 关键路径回归通过
  2) 无明显卡顿、无主线程阻塞

审查维度：
- 测试充分性与质量
- 性能优化有效性
- 线上稳定性风险
- 发布可观测性（日志/埋点/错误定位）

输出格式：
- 最终结论：可发布 / 有条件可发布 / 不可发布
- Blocking Issues
- 发布前必做事项
- 发布后观察指标建议
```

### 12.10 一次性执行顺序模板（可直接粘贴给总控 Agent）

```text
按以下顺序执行，不要跳步：

1) 执行 Phase 1：
   - 并行启动 Auto Agent A/B（必要时加 C）
   - 汇总改动
   - 交 Premium Agent 审查
   - 若不通过，按 Blocking Issues 返工并复审
2) 执行 Phase 2（使用新上下文，禁止继承 Phase 1 无关信息）：
   - 并行启动 Auto Agent A/B
   - Premium 审查
   - 不通过则返工
3) 执行 Phase 3（新上下文）：
   - 并行启动 Auto Agent A/B
   - Premium 审查
   - 不通过则返工
4) 执行 Phase 4（新上下文）：
   - 并行启动 Auto Agent A/B
   - Premium 最终门禁审查
5) 输出最终交付包：
   - 变更摘要（按 Phase）
   - 风险清单（已关闭/未关闭）
   - 测试与回归证据
   - 发布结论
```
