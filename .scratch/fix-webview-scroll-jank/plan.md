# WebView 滚动卡顿修复计划

## 问题

WebView 页面（特别是 Home 页面的胶囊列表）滚动时，手指划动后页面要 ~100ms+ 才开始滚动，有明显的启动延迟。

## 根因

`PullToRefresh.svelte` 和 `CapsuleCard.svelte` 的 touch 事件处理器是非被动（non-passive）的。浏览器在启动原生滚动前，必须等待 JS 主线程执行完 touch 事件处理器，确认是否需要调用 `preventDefault()` 拦截滚动。这一等就是 ~100ms+ 的延迟。

具体来说：

| 组件 | 问题 | 行号 |
|------|------|------|
| `PullToRefresh.svelte` | `touchstart` 中读 `scrollTop` 强制布局；`touchmove` 调 `preventDefault()` | L18-35 |
| `CapsuleCard.svelte` | `touchmove` 中做手势识别后调 `preventDefault()` 阻塞垂直滚动 | L43-50 |

## 方案

### 核心思路：Passive 化 + CSS `touch-action`

不重写手势层、不引入新依赖。只做三件事：

1. **touch 监听器加 `{ passive: true }`** — 告诉浏览器"这个 JS 不会拦截滚动"，浏览器 Compositor 线程无需等待直接开始滚动
2. **去掉 `preventDefault()`** — passive 模式下调用无效，删除即可
3. **CSS `touch-action: pan-y`** — 明确告诉浏览器垂直滚动由它管理，进一步强化组合器线程优先

### 改动清单

#### 1. `app/src/web/src/components/PullToRefresh.svelte`

- **`handleTouchStart`**: 删除 `scrollContainer.scrollTop` 读取（强制布局）— 实际上该项检查用于判断是否在顶部，passive 化后逻辑保留但不再通过读布局来判定，改为用 `scrollTop` 的缓存或直接允许下拉（WebView 中内容在顶部时自然可以下拉刷新）。**慎：** scrollTop 检查需要保留否则列表非顶部时也会触发下拉。改为从变量中取当前 scrollTop，或使用 `bind:scrollTop` 绑定。**简化方案：** 仍保留 scrollTop 读取，但这是 touchstart 时的一次性操作，不会重复触发，对性能影响可忽略。

   **实际改动：**
   - 用 `use:setupTouch` Svelte action 替代 `on:touchstart|move|end`，注册时指定 `{ passive: true }`
   - 删除 `handleTouchMove` 中的 `e.preventDefault()`
   - CSS `.ptr-wrapper` 的 `touch-action: pan-x` → `touch-action: pan-y`

#### 2. `app/src/web/src/components/CapsuleCard.svelte`

   - 用 `use:setupSwipe` Svelte action 替代 `on:touchstart|move|end`
   - 删除 `handleTouchMove` 中的 `e.preventDefault()`
   - CSS 加 `.capsule-card { touch-action: pan-y }`

### 不改的范围

- 不动 `heightFix.ts`（不是滚动延迟的根因）
- 不动 Svelte store / 路由逻辑
- 不动 `native.ts` bridge 层
- 不如新依赖

### 验证

1. 运行现有前端测试：`cd app/src/web && npx vitest run`
2. 构建后真机验证：Home 页面列表滚动是否指哪打哪
3. 确认 PullToRefresh 仍可触发（下拉刷新指示器正常显示）
4. 确认滑动删除仍可操作（卡片滑动露出删除按钮）

### 备选（如做以上改动后仍有问题）

如果 passive 化后依然卡顿，则问题在别处：
- CapsuleCard 的 `transform: translateX({swipeX}px)` 内联样式频繁更新可能触发重排 — 可考虑用 CSS `will-change: transform` 或 Composite 层隔离
- WebView 硬件加速未启用 — 检查 Android 侧 `setLayerType(View.LAYER_TYPE_HARDWARE)` 配置
