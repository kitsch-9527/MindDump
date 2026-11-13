# 主页右滑显示删除按钮 — 设计文档

## 目标

在主页胶囊列表的卡片上支持右滑手势，露出左侧红色删除按钮，点击后删除该胶囊。

## 改动范围

- `CapsuleCard.svelte` — 新增 touch 手势处理、删除按钮渲染、点击隔离
- `CapsuleList.svelte` — 在 `<CapsuleCard>` 上新增 `on:deleted` 事件监听，触发 `loadDates()` 刷新列表

## 交互设计

### 手势定义
- 手指在卡片上水平向右滑动
- 仅当横滑距离 > 纵滑距离时判为右滑手势，否则视为垂直滚动
- 滑动的有效范围：0px ~ 80px

### 状态转换

```
静止态 (swipeX=0)
  │  touchstart → isOpen 时 snap 回 0，否则开始右滑跟踪
  ▼
滑动中 (0 < swipeX < 80)  —  跟手实时更新 translateX
  │  touchend
  ├─ swipeX ≥ 40px → snap 到 80px（露出按钮），isOpen=true
  │    ├─ 点击"删除" → 删除 → snap 回 0 → loadDates()
  │    └─ 任意触屏（touchstart）→ snap 回 0
  └─ swipeX < 40px → snap 回 0
```

### 视觉布局

```
┌─ .capsule-card-wrapper (overflow: hidden) ──────────┐
│  ┌─ .delete-btn (absolute, left:0, w:72px) ─┐       │
│  │  删除                                       │       │
│  └──────────────────────────────────────────────┘       │
│  ┌─ .capsule-card (relative, translateX) ──────────┐   │
│  │  (原有卡片内容)                                     │   │
│  └──────────────────────────────────────────────────┘   │
└────────────────────────────────────────────────────────┘
```

## 实现要点

### 1. Touch 事件绑定
在 CapsuleCard 的根容器（当前是 `.capsule-card` 元素）上绑定：

```ts
let startX = 0;
let startY = 0;
let swipeX = 0;
let isSwiping = false;
let isOpen = false;

function handleTouchStart(e: TouchEvent) {
  startX = e.touches[0].clientX;
  startY = e.touches[0].clientY;
  isSwiping = false;
  // 按钮已打开时，任何触屏即关闭
  if (isOpen) {
    swipeX = 0;
    isOpen = false;
  }
}

function handleTouchMove(e: TouchEvent) {
  if (isOpen) return; // 关闭动画中，忽略手势
  const dx = e.touches[0].clientX - startX;
  const dy = e.touches[0].clientY - startY;
  if (Math.abs(dx) < Math.abs(dy) && !isSwiping) return;
  isSwiping = true;
  e.preventDefault();
  swipeX = Math.max(0, Math.min(dx, 80));
}

function handleTouchEnd() {
  if (!isSwiping) return;
  if (swipeX >= 40) {
    swipeX = 80;
    isOpen = true;
  } else {
    swipeX = 0;
  }
}
```

### 2. 点击事件隔离
- 卡片本体点击 `dispatch("open")`：仅当 `!isSwiping && !isOpen` 时触发
- 删除按钮点击：`e.stopPropagation()` 防止冒泡到卡片，直接触发删除

### 3. 删除流程
```ts
async function handleDelete(e: Event) {
  e.stopPropagation();
  await Native.deleteCapsule(capsule.id);
  dispatch("deleted"); // CapsuleList 监听并 reloadDates()
}
```

CapsuleList 中监听 `deleted` 事件触发 `loadDates()` 刷新列表：

```svelte
<CapsuleCard {capsule} on:open={() => navToEditor(capsule.id)} on:deleted={loadDates} />
```

### 4. 样式
- 按钮：红色背景 `#e53935`，白色文字，圆角，垂直居中
- 弹出状态：`transition: transform 0.2s ease`
- 滑动中：无 transition（跟手）
- swipeX 通过 style 绑定到 translateX

### 5. 边缘情况
- 每次 touchstart 时如果按钮已打开（isOpen=true），自动 snap 回 0
- 快速多次滑动：以最后一次 touchend 为准
- 横向滑动时阻止默认滚动行为
- 删除后无需 Toast 提示（当前设计不包含撤销）
