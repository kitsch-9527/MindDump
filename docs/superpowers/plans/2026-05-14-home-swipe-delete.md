# 主页右滑显示删除按钮 — 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 主页胶囊列表支持右滑露出红色删除按钮，点击删除后刷新列表

**Architecture:** CapsuleCard.svelte 新增 touch 手势处理 + 删除按钮 UI，CapsuleList.svelte 新增 deleted 事件监听实现列表刷新

**Tech Stack:** Svelte 5 (runes mode), TypeScript, Tailwind CSS

---

### Task 1: CapsuleCard — 新增滑动手势和删除按钮

**Files:**
- Modify: `app/src/web/src/components/CapsuleCard.svelte:1-100`

- [ ] **Step 1: 在 script 中添加 touch 处理和 delete 逻辑**

在 `<script>` 块中 `export let capsule` 和 `dispatch` 之后、模板之前插入以下代码：

```ts
  // --- swipe-to-delete ---
  let startX = 0;
  let startY = 0;
  let swipeX = 0;
  let isSwiping = false;
  let isOpen = false;

  function handleTouchStart(e: TouchEvent) {
    startX = e.touches[0].clientX;
    startY = e.touches[0].clientY;
    isSwiping = false;
    if (isOpen) {
      swipeX = 0;
      isOpen = false;
    }
  }

  function handleTouchMove(e: TouchEvent) {
    if (isOpen) return;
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

  async function handleDelete(e: Event) {
    e.stopPropagation();
    await Native.deleteCapsule(capsule.id);
    swipeX = 0;
    isOpen = false;
    dispatch("deleted");
  }
```

- [ ] **Step 2: 修改模板 — 添加删除按钮和滑动容器**

将原有的 `.capsule-card` 元素替换为：

```svelte
<div class="card-wrapper">
  <button class="delete-btn" on:click={handleDelete} aria-label="Delete capsule">
    删除
  </button>
  <!-- svelte-ignore a11y-no-static-element-interactions -->
  <div
    class="capsule-card {stripeClass}"
    role="button"
    tabindex="0"
    on:touchstart={handleTouchStart}
    on:touchmove={handleTouchMove}
    on:touchend={handleTouchEnd}
    on:click={() => { if (!isSwiping && !isOpen) dispatch("open"); }}
    on:keydown={(e) => e.key === 'Enter' && dispatch("open")}
    style="transform: translateX({swipeX}px); transition: {isSwiping ? 'none' : 'transform 0.2s ease'}"
  >
    <div class="card-body">
      <p class="card-preview">{previewText(capsule.content)}</p>
      <div class="card-meta">
        <span class="card-time">{formatTime(capsule.updatedAt)}</span>
        {#if todoProgress}
          <span class="card-todo-progress">{todoProgress}</span>
        {/if}
        <span class="card-type-chip {typeClass}">{capsuleDisplayLabel(capsule.capsuleType)}</span>
      </div>
    </div>
    {#if capsule.mediaItems?.length}
      <div class="card-thumbnails">
        {#each capsule.mediaItems.slice(0, 3) as media}
          <img src={media.uri} alt="" class="card-thumb" />
        {/each}
      </div>
    {/if}
  </div>
</div>
```

- [ ] **Step 3: 添加删除按钮和 card-wrapper 样式**

在 `<style>` 块末尾添加：

```css
  .card-wrapper {
    position: relative;
    overflow: hidden;
    margin: 4px 0;
  }
  .delete-btn {
    position: absolute;
    left: 0;
    top: 0;
    bottom: 0;
    width: 72px;
    background: #e53935;
    color: #fff;
    border: none;
    border-radius: 0 8px 8px 0;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    z-index: 0;
  }
  .delete-btn:active {
    background: #c62828;
  }
```

并调整 `.capsule-card` 原有 margin 移除（已转移到 `.card-wrapper`）以及添加 `position: relative; z-index: 1; background: var(--md-paper);`。

---

### Task 2: CapsuleList — 添加 on:deleted 事件监听

**Files:**
- Modify: `app/src/web/src/components/CapsuleList.svelte:24`

- [ ] **Step 1: 在 CapsuleCard 标签上添加 on:deleted**

将 `CapsuleList.svelte` 第 24 行的 `<CapsuleCard>` 从：

```svelte
      <CapsuleCard {capsule} on:open={() => navToEditor(capsule.id)} />
```

改为：

```svelte
      <CapsuleCard {capsule} on:open={() => navToEditor(capsule.id)} on:deleted={loadDates} />
```

---

### Task 3: 验证构建

- [ ] **Step 1: 运行 Svelte 前端类型检查**

```bash
cd app/src/web && npx svelte-check
```

Expected: 无类型错误

- [ ] **Step 2: 运行 Svelte 前端构建**

```bash
cd app/src/web && npm run build
```

Expected: 无报错，产出到 ../main/assets/web/

- [ ] **Step 3: 运行 Android 测试**

```bash
cd /Users/kitsch/code/anzhuo/MindDump && ./gradlew testDebugUnitTest
```

Expected: 已有测试全部通过

- [ ] **Step 4: Commit**

```bash
jj commit -m "feat(home): 主页右滑显示删除按钮 — CapsuleCard touch手势 + 删除按钮"
```
