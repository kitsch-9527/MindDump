# 主页快速捕获卡片 — 需求规格与 UI 场景文档

> 版本: 1.0
> 日期: 2026-05-14
> 状态: 已交付
> 关联文件: `app/src/web/src/components/QuickCaptureSheet.svelte`

---

## 1. 功能概述

主页快速捕获卡片（QuickCaptureSheet）是 MindDump 的核心快速记录入口。用户在主页点击右下角 FAB "+" 按钮后，底部弹出输入卡片并自动唤起键盘，用户可在不离开主页的情况下完成胶囊的创建和提交。

### 1.1 触发入口

| 触发方式 | 效果 |
|----------|------|
| 点击主页 FAB "+" 按钮 | 打开快速捕获卡片 |
| 点击卡片外遮罩层 | 关闭卡片 |
| Android 返回键 | 关闭卡片 |
| ESC 键（外接键盘） | 关闭卡片 |

### 1.2 交互流程

```
用户点击 "+" 
  → FAB 保持可见（背景半透明遮罩覆盖）
  → 卡片从底部滑入（200ms，ease-out 曲线）
  → 键盘自动弹出
  → 文本输入框自动获得焦点
  
用户编辑内容
  → 选择胶囊类型
  → 输入文本（多行，自动扩展）
  → (可选) 添加附件
  → (可选) 使用格式工具

用户点击发送
  → 发送按钮显示 loading 旋转动画
  → 调用 Native.saveCapsule()
  → 保存成功 → 卡片收起（150ms）→ 列表刷新
  → 保存失败 → 卡片保持打开，错误输出到控制台

用户取消
  → 点击遮罩层 / 返回键 / ESC
  → 卡片滑出（150ms）→ 状态重置
```

---

## 2. UI 布局

### 2.1 整体结构

```
┌──────────────────────────────────────────────────┐
│  ░░░░░░░░░░ 半透明遮罩层 (rgba(0,0,0,0.3)) ░░░░░░░░░░ │
│                                                    │
│                                                    │
│  ┌────────────────────────────────────────────┐    │
│  │  [●RED] [○ORANGE] [●BLUE] [○GREEN] [○PURPLE] │    │  ← 类型选择器
│  │────────────────────────────────────────────│    │
│  │                                            │    │
│  │  What's on your mind?                       │    │  ← 输入框
│  │  (多行，自动扩展至最大 40vh)                  │    │
│  │                                            │    │
│  │────────────────────────────────────────────│    │
│  │  [🖼img] [🖼img] [+添加]                     │    │  ← 附件预览（可选）
│  │────────────────────────────────────────────│    │
│  │  [🖼] [📷] │ [B] [≡]               [↑]    │    │  ← 工具栏 + 发送
│  └────────────────────────────────────────────┘    │
│                                                    │
│  ◄══════ 键盘区域 ══════►                          │
└──────────────────────────────────────────────────┘
```

### 2.2 尺寸规格

| 区域 | 高度 | 说明 |
|------|------|------|
| 类型选择器行 | 44px | flex-shrink: 0，固定高度 |
| 文本输入框 | flex: 1 | min-height: 60px，最大 40vh |
| 附件预览行 | 64px + padding | 无附件时隐藏 |
| 工具栏行 | 56px | flex-shrink: 0 |
| 整体卡片 | max-height: 40vh | 超出可内部滚动 |

### 2.3 胶囊类型选择器

使用已有的 `CapsuleTypePicker` 组件，修改为 `compact` 模式。

| 类型 | 颜色 | CSS 变量 |
|------|------|----------|
| RED（重要） | #E74C3C 红色 | `--md-red` |
| ORANGE（待办） | #E67E22 橙色 | `--md-orange` |
| BLUE（闪念） | #2D6DB5 蓝色 | `--md-blue` |
| GREEN（聊天） | #00B894 绿色 | `--md-green` |
| PURPLE（灵感） | #9B59B6 紫色 | `--md-purple` |

- 默认选中 BLUE
- 点击切换，选中项高亮，非选中项半透明
- "ALL" 选项存在但功能上被过滤（点击无效果）

### 2.4 文本输入框

| 属性 | 值 |
|------|-----|
| 类型 | `<textarea>` |
| placeholder | "What's on your mind?" |
| 字号 | 16px |
| 行高 | 1.5 |
| 颜色 | `--md-primary` |
| 背景 | `--md-paper` |
| 边框 | 无 |
| 高度 | 自动扩展（scrollHeight），最小 60px |
| 溢出 | overflow-y: auto（超过最大高度时） |
| 发送中 | disabled + opacity 0.6 |

**交互细节:**
- 进入时自动获取焦点 (`el.focus()`)
- 输入时自动调整高度 (`textarea.style.height = scrollHeight + 'px'`)
- 内容为纯文本，不支持富文本

### 2.5 附件预览区

| 状态 | 显示 |
|------|------|
| 无附件 | 完全隐藏 (`{#if attachments.length > 0}`) |
| 有附件 | 水平滚动缩略图行 |

**缩略图规格:**
- 尺寸: 48x48px
- 圆角: 8px
- 间距: 8px
- 图片: `object-fit: cover`
- 非图片: "📄" 占位符

**删除按钮:**
- 右上角悬停叠加
- 圆形，红色背景 (`--md-error`)
- `×` 符号，18px
- 点击从 attachments 数组移除
- 移除时若为 blob: URL 则调用 `URL.revokeObjectURL()`

### 2.6 工具栏

| 按钮 | 图标 | 行为 |
|------|------|------|
| 相册 | 🖼 | 调用 `Native.pickMedia()`，失败则降级到 `<input type="file">` |
| 拍照 | 📷 | `<input type="file" accept="image/*" capture="environment">` |
| 分隔线 | │ | 纯样式 |
| B | **B** | 选区加 `**` 或插入 `****` 光标居中 |
| 列表 | ≡ | 插入 `- ` |
| 弹性空间 | — | flex: 1 |
| 发送 | ↑ | 提交胶囊（空内容时置灰） |

**按钮规格:**
- 尺寸: 40x40px，touch target 44x44
- 圆角: 8px
- 点击反馈: `--md-gutter` 背景闪烁
- 发送中 disabled: opacity 0.3

### 2.7 发送按钮

| 状态 | 样式 |
|------|------|
| 内容为空 | opacity 0.5, background `--md-gutter`, color `--md-secondary`, disabled |
| 有内容 | opacity 1, background `--md-accent`, color `--md-top-bar-fg`, 可点击 |
| 发送中 | 显示旋转 spinner（18px 白色圆环动画） |

**动画细节:**
- 状态切换: 140ms transition
- 旋转动画: 0.6s linear infinite

---

## 3. 交互状态

### 3.1 状态机

```
                    点击 FAB
    ──────────────────────────►
    │                           │
    │     CLOSED                │      OPENING
    │   (初始状态)               │   (展开动画中 200ms)
    │                           │
    ◄───────────────────────────┤
    动画完成                      │ 动画完成
                                 │
                                 ▼
                              OPEN
                           (可交互)
                              │     │
                   点击遮罩    │     │ 点击发送
                   返回键/ESC  │     │
                              ▼     ▼
                         CLOSING    SENDING
                       (收起动画    │  (请求中)
                        150ms)      │
                              │     │
                              │     │ 成功
                              │     ▼
                              │  CLOSING
                              │  (收起动画 150ms)
                              │     │
                              └─────┤
                                     ▼
                                  CLOSED
                               (回到初始状态)
```

### 3.2 错误状态

| 场景 | 行为 |
|------|------|
| Native.saveCapsule() 抛出异常 | console.error 输出错误，sending=false，卡片保持打开 |
| Native.pickMedia() 返回空或异常 | 降级到 HTML file input |
| 附件文件无法读取 | 静默失败，不影响其他功能 |

### 3.3 边界情况

| 场景 | 处理 |
|------|------|
| 内容为空时点击发送 | 按钮 disabled，无反应 |
| 快速连续点击发送 | sending 保护（early return if sending） |
| 发送中点击遮罩层 | handleCancel 忽略（early return if sending） |
| 发送中切换类型 | 按钮 disabled，不可交互 |
| 关闭动画中重新打开 | clearTimeout(closeTimeout) 防止旧定时器误触发 |
| 父组件外部设置 isOpen=false | reactive block 处理清除逻辑 |
| 多附件快速添加/删除 | 数组状态批量更新，无闪烁 |

---

## 4. 数据模型

### 4.1 组件状态

```typescript
interface QuickCaptureSheetState {
  isOpen: boolean;          // 父组件控制：是否显示
  capsuleType: string;      // 当前选择类型，默认 "BLUE"
  text: string;             // 输入文本，默认 ""
  attachments: Array<{      // 附件列表
    uri: string;
    mimeType: string;
  }>;
  sending: boolean;         // 发送中标识
  mounted: boolean;         // 内部：DOM 是否挂载
  slideIn: boolean;         // 内部：展开动画是否完成
}
```

### 4.2 提交的胶囊对象

```typescript
interface CapsulePayload {
  id: '';                       // 新胶囊
  content: string;              // text.trim()
  capsuleType: string;          // 当前选择
  tags: [];                     // 无标签
  source: 'home_list';         // 触发源
  attributionSource: null;
  todoItems: [];
  mediaItems: Array<{
    uri: string;
    mimeType: string;
    isVoice: false;
    fileName: '';
  }>;
  createdAt: number;            // Date.now()
  updatedAt: number;            // Date.now()
}
```

### 4.3 事件接口

| 事件名 | 触发时机 | 载荷 |
|--------|----------|------|
| `submit` | 保存成功，卡片关闭后 | 无 |
| `cancel` | 用户取消，卡片关闭后 | 无 |
| `attachmentsChange` | 附件数组变化 | `attachments: Attachment[]` |

---

## 5. 动画规格

| 动画 | 持续时间 | 缓动函数 | 操作的 CSS |
|------|----------|----------|------------|
| 遮罩层淡入 | 200ms | 默认 ease-out | opacity via Svelte fade transition |
| 遮罩层淡出 | 150ms | 默认 ease-out | opacity via Svelte fade transition |
| 卡片滑入 | 200ms | `cubic-bezier(0.05, 0.7, 0.1, 1.0)` | `translateY(100%) → translateY(0)` |
| 卡片滑出 | 150ms | `cubic-bezier(0.05, 0.7, 0.1, 1.0)` | `translateY(0) → translateY(100%)` |
| 发送按钮状态切换 | 140ms | `var(--md-ease-standard)` | opacity, background, color |

---

## 6. 无障碍要求

| 要求 | 实现方式 |
|------|----------|
| 角色声明 | `<div role="dialog" aria-modal="true">` |
| 标签 | `aria-label="Quick capture"` |
| 按钮标签 | 所有工具栏和操作按钮有 `aria-label` |
| 键盘关闭 | 遮罩层 `on:keydown` 处理 Escape 键 |
| 焦点管理 | 展开时自动聚焦文本框 |
| 闭包区外点击关闭 | `on:click|self` 仅在遮罩层自身触发 |

---

## 7. 测试场景

### 7.1 基本交互（P0）

| ID | 场景 | 步骤 | 预期 |
|----|------|------|------|
| TC1 | 展开卡片 | 点击 FAB "+" | 遮罩层淡入 → 卡片滑入 → 键盘弹出 → 输入框获焦 |
| TC2 | 遮罩层关闭 | 卡片展开后点击遮罩层 | 卡片滑出 → 状态重置 |
| TC3 | 返回键关闭 | 卡片展开后按返回键 | 同 TC2 |
| TC4 | ESC 关闭 | 外接键盘按 ESC | 同 TC2 |
| TC5 | 空内容发送 | 直接点击发送 | 按钮 disabled，无响应 |
| TC6 | 输入后发送 | 输入文本 → 点击发送 | 发送按钮显示 spinner → 保存 → 卡片收起 → 列表刷新 |

### 7.2 类型选择（P1）

| ID | 场景 | 预期 |
|----|------|------|
| TC7 | 默认类型 | BLUE 高亮选中 |
| TC8 | 切换类型 | 点击 GREEN → GREEN 高亮，BLUE 取消高亮 |

### 7.3 文本输入（P1）

| ID | 场景 | 预期 |
|----|------|------|
| TC9 | 输入文本 | 文本框高度随内容自动增长 |
| TC10 | 大量文本 | 不超过 40vh，超出滚动 |
| TC11 | 发送按钮状态 | 空内容置灰 → 有内容高亮 |

### 7.4 格式工具（P2）

| ID | 场景 | 预期 |
|----|------|------|
| TC12 | B 按钮（有选区） | 选区包裹 `**...**` |
| TC13 | B 按钮（无选区） | 插入 `****` 光标居中 |
| TC14 | 列表按钮 | 插入 `- ` |

### 7.5 附件管理（P2）

| ID | 场景 | 预期 |
|----|------|------|
| TC15 | 添加图片附件 | 预览区显示缩略图 |
| TC16 | 删除附件 | 预览区移除对应缩略图 |
| TC17 | 清空附件 | 预览区隐藏 |
| TC18 | 初始无附件 | 预览区不显示 |

### 7.6 错误处理（P2）

| ID | 场景 | 预期 |
|----|------|------|
| TC19 | 保存失败 | 卡片保持打开，console.error |
| TC20 | 发送中再次点击 | 忽略，saveCapsule 仅调用一次 |
| TC21 | 快速开合 | 动画不冲突，状态一致 |

---

## 8. 已知限制

| 限制 | 说明 | 后续改进方向 |
|------|------|-------------|
| 标签输入 | 当前不支持标签 | 工具栏添加 # 按钮→展开标签输入区 |
| 来源输入 | 硬编码为 "home_list" | 添加来源编辑字段 |
| 语音录制 | 不支持 | 保持为 FAB "+" 的主要功能，语音入口待定 |
| Markdown 渲染 | 纯文本输入，无预览 | 可选切换预览模式 |
| 附件类型 | 仅支持图片 | 扩展为支持任意文件 |
| 错误提示 | 仅 console 日志，无 UI 提示 | 添加 Toast 或内联错误提示 |
| 焦点陷阱 | 无 strict focus trapping | 移动端场景下影响较小 |
