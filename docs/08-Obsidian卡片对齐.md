# Step 8: Obsidian 插件卡片对齐

> **概要**: 改造 obsidian-minddump-plugin 的 MindDumpView 卡片显示效果，与本项目 Android 端对齐
> **前置依赖**: Step 7（FNS 同步已就绪，数据可互通）
> **涉及文件**: `obsidian-minddump-plugin/src/types.ts`, `utils.ts`, `view.ts`, `styles.css`

---

## 1. 规格说明

### 1.1 对齐目标

**Android 端卡片样式（目标效果）**:
```
┌──┬──────────────────────────────┐
│  │ 文本预览（120ch, 3行）       │  ← left 4px stripe（类型色）
│▌ │ 时间  2/3  FLASH             │  ← meta：时间 · TYPE chip · TODO 进度
│  │ [缩略图][缩略图][缩略图]     │  ← 前 3 张缩略图
└──┴──────────────────────────────┘
```

**Obsidian 端改造后**:
```
┌──────────────────────────────────────────────┐
│ 14:30  FLASH  更新于 2026-05-11 14:30   [⋮]  │  ← meta 行（固定高度）
│                                              │
│ Markdown 全文渲染（限高）                     │  ← content 区域
│ ...                                          │
│ ───────────────────────────── 渐变遮罩 ────── │  ← 超出 max-height 时显示
│                   [展开 ▼]                   │
│                                              │
│ [缩略图][缩略图]                              │  ← attachment 缩略图行
└──────────────────────────────────────────────┘
```

### 1.2 数据映射

**MindDump TS 接口新增字段**:

```typescript
interface MindDump {
    // 已有字段
    id: string;
    createdAt: string; updatedAt: string;
    date: string; time: string;
    content: string;
    tags: string[];
    source: string;
    fullText: string;
    attachments?: string[];
    attachmentTypes?: ("image" | "file")[];
    filePath?: string;
    deleted?: boolean;

    // 新增字段（卡片对齐需要）
    capsuleType: string;           // "FLASH" | "IMPORTANT" | "TODO" | "CHAT" | "INSPIRATION"
}
```

**capsuleType 从 tags 解析**: 遍历 `tags[]`，匹配 `闪念/` 前缀 → 映射表还原为 CapsuleType → 无效时回退 FLASH

| Jot tag | CapsuleType |
|---------|------------|
| 闪念/笔记 | FLASH |
| 闪念/重要 | IMPORTANT |
| 闪念/待办 | TODO |
| 闪念/聊天 | CHAT |
| 闪念/灵感 | INSPIRATION |

### 1.3 卡片模板

**Meta 行**: `时间 · 类型chip · [更新于...]`
- TODO 进度仅当内容含 checklist 时显示
- 类型 chip 颜色 = 对应 capsuleType 颜色值

**内容区域**: 完整 Markdown 渲染 + `max-height` 限制 + 底部渐变遮罩 + 展开/收起

### 1.4 类型颜色

| CapsuleType | 颜色 |
|------------|------|
| FLASH | `#2D6DB5` |
| IMPORTANT | `#E74C3C` |
| TODO | `#E67E22` |
| CHAT | `#00B894` |
| INSPIRATION | `#9B59B6` |

### 1.5 Obsidian 端布局变更

| 元素 | 改造前 | 改造后 |
|------|--------|--------|
| 顶部输入框 | 内联快速输入框 | 移除 |
| 新增入口 | 快速输入框 | 右下角 FAB（弹出 CaptureModal） |
| 卡片样式 | 全文渲染 | 限高 + 遮罩 + 展开 |
| 类型筛选 | 仅标签筛选 | 新增 闪念/ 标签入口 |
| 右面板 | 日历/标签（保留） | 保留 |

---

## 2. 实施步骤（按文件顺序）

### 2.1 types.ts

1. MindDump 接口新增 `capsuleType: string` 字段
2. 添加 capsuleType 颜色映射常量（见 §1.4）

### 2.2 utils.ts

1. `parseFileContent()` 增加 capsuleType 解析逻辑：遍历 tags 匹配 `闪念/` 前缀 → 映射表还原
2. 添加 `deriveCapsuleType(tags: string[]): string` 工具函数
3. 回退值：无匹配时返回 `"FLASH"`

### 2.3 view.ts

1. `renderMindDumpList()` 改造卡片渲染模板：
   - 替换原有 meta 行为新格式（时间 · 类型chip · 更新于）
   - 添加左侧 4px 类型色条
   - 内容区域 `max-height` + CSS 渐变遮罩
   - 多个卡片按日期分组
   - 右下角 FAB（点击弹出 CaptureModal）
2. 移除顶部内联快速输入框

### 2.4 styles.css

新增样式：
- `.md-stripe-{type}` — 左侧 4px 色条
- `.md-chip-{type}` — 类型 chip（背景色 + 白色文字）
- 内容区域 `max-height` + `overflow: hidden` + 渐变遮罩
- FAB（`position: fixed`, `bottom: 2rem`, `right: 2rem`）
- 展开/收起按钮样式

---

## 3. 验证清单

| # | 检查项 | 方法 |
|---|--------|------|
| 1 | 解析 `#闪念/重要` tag → capsuleType="IMPORTANT" | 单元测试 |
| 2 | 无 `闪念/` tag → 回退 capsuleType="FLASH" | 单元测试 |
| 3 | 卡片显示类型色条 + 类型 chip，颜色与类型匹配 | UI 验证 |
| 4 | 内容区域限高 + 渐变遮罩 + 展开/收起 | UI 验证 |
| 5 | TODO 胶囊显示进度（completed/total） | UI 验证 |
| 6 | 移除顶部内联输入框，FAB 显示在右下角 | UI 验证 |
| 7 | FAB 点击弹出 CaptureModal | UI 验证 |
| 8 | 日期分组正确（按天分组） | UI 验证 |
