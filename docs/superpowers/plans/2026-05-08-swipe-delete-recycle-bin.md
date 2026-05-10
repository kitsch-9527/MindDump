# Swipe Delete & Recycle Bin Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add right-swipe-to-delete on home page capsule cards and a dedicated recycle bin page with restore/permanent-delete/clear-all operations.

**Architecture:** Three-layer: (1) Native Kotlin (repository + WebBridge) for data operations, (2) Svelte SPA stores for state, (3) Svelte components for UI. Swipe uses native touch events on CapsuleCard. RecycleBin reuses CapsuleCard styling pattern.

**Tech Stack:** Kotlin (CapsuleRepository + WebBridge), TypeScript (store + bridge), Svelte 5 (components)

---

### Task 1: Add `deleteHardAllArchived()` to CapsuleRepository

**Files:**
- Modify: `core/src/main/java/com/minddump/core/data/CapsuleRepository.kt` (add method near `deleteHardById` ~line 367)

- [ ] **Step 1: Add `deleteHardAllArchived()` method**

```kotlin
// After deleteHardById (~line 367)
suspend fun deleteHardAllArchived(): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val archived = flashCapsuleDao.observeDeleted().first()
        archived.forEach { capsule ->
            val mediaItems = mediaDao.listByCapsuleId(capsule.id)
            mediaItems.forEach { mediaItem ->
                deleteAppLocalAttachmentFileIfUnreferenced(mediaItem.uri)
            }
            mediaDao.deleteByCapsuleIdSync(capsule.id)
            todoItemDao.deleteByCapsuleId(capsule.id)
            flashCapsuleDao.deleteById(capsule.id)
        }
    }
}
```

- [ ] **Step 2: Build module to verify compilation**

Run: `./gradlew :core:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
jj describe -m "feat(core): add deleteHardAllArchived batch method"
```

### Task 2: Add `permanentlyDeleteAllArchived()` to WebBridge

**Files:**
- Modify: `app/src/main/java/com/minddump/app/web/MindDumpWebBridge.kt` (add method near `permanentlyDeleteCapsule` ~line 209)

- [ ] **Step 1: Add bridge method**

```kotlin
@JavascriptInterface
fun permanentlyDeleteAllArchived(): String {
    runBlocking { capsuleRepository.deleteHardAllArchived() }
    return "{}"
}
```

Place after `permanentlyDeleteCapsule` (~line 209).

- [ ] **Step 2: Build module**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
jj describe -m "feat(app): add permanentlyDeleteAllArchived bridge method"
```

### Task 3: Add `permanentlyDeleteAllArchived()` to JS bridge

**Files:**
- Modify: `app/src/web/src/bridge/native.ts` (add method after `permanentlyDeleteCapsule` ~line 141)

- [ ] **Step 1: Add typed method**

```typescript
// After permanentlyDeleteCapsule (~line 141)
permanentlyDeleteAllArchived(): void {
    call<void>("permanentlyDeleteAllArchived");
},
```

- [ ] **Step 2: Commit**

```bash
jj describe -m "feat(web): add permanentlyDeleteAllArchived JS bridge method"
```

### Task 4: Add store methods for delete & archive loading

**Files:**
- Modify: `app/src/web/src/stores/capsuleStore.ts` (add `removeCapsuleFromGroups`, `archivedDateGroups`, `loadArchivedDates`)

- [ ] **Step 1: Add archive store and helper methods**

```typescript
// After the existing `loadDates` function (~line 83)

export const archivedDateGroups = writable<DateGroup[]>([]);

export async function loadArchivedDates() {
    try {
        const dates = await Native.getArchivedCapsuleDates();
        const populated = await Promise.all(
            dates.map(async (date: string) => {
                const capsules = await Native.getArchivedCapsulesByDate(date);
                return { date, capsules } as DateGroup;
            })
        );
        archivedDateGroups.set(populated);
    } catch (e) {
        console.error("loadArchivedDates: ERROR:", e);
    }
}

export function removeCapsuleFromGroups(id: string) {
    dateGroups.update(groups =>
        groups
            .map(g => ({
                ...g,
                capsules: g.capsules.filter(c => c.id !== id),
            }))
            .filter(g => g.capsules.length > 0)
    );
}

export function removeArchivedCapsuleFromGroups(id: string) {
    archivedDateGroups.update(groups =>
        groups
            .map(g => ({
                ...g,
                capsules: g.capsules.filter(c => c.id !== id),
            }))
            .filter(g => g.capsules.length > 0)
    );
}
```

- [ ] **Step 2: Build SPA to verify**

Run: `cd app/src/web && npm run build`
Expected: Build succeeds (may have type errors to fix)

- [ ] **Step 3: Commit**

```bash
jj describe -m "feat(web): add archive store methods and removeCapsuleFromGroups"
```

### Task 5: Add swipe gesture to CapsuleCard

**Files:**
- Modify: `app/src/web/src/components/CapsuleCard.svelte` (add touch swipe + delete button)
- Modify: `app/src/web/src/components/CapsuleList.svelte` (add swipe state mgmt + delete handler)

- [ ] **Step 1: Rewrite CapsuleCard.svelte with swipe support**

```svelte
<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleItem } from "../stores/capsuleStore";

  export let capsule: CapsuleItem;
  export let swipedId: string | null = null;

  const dispatch = createEventDispatcher();
  const stripeClass = `md-stripe-${capsule.capsuleType.toLowerCase()}`;
  const typeClass = `md-chip-${capsule.capsuleType.toLowerCase()}`;
  const SWIPE_THRESHOLD = 40; // px to start swipe
  const REVEAL_WIDTH = 80; // px of delete button revealed

  let touchStartX = 0;
  let touchCurrentX = 0;
  let isSwiping = false;
  let cardOffset = 0;
  let isAnimating = false;

  function formatTime(ts: number): string {
    const d = new Date(ts);
    return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }

  function previewText(content: string): string {
    return content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120);
  }

  // Sort: incomplete first, then by order
  const sortedTodoItems = capsule.todoItems
    ? [...capsule.todoItems].sort((a, b) => {
        if (a.completed !== b.completed) return a.completed ? 1 : -1;
        return a.order - b.order;
      })
    : [];

  const todoPreview = sortedTodoItems.slice(0, 3);
  const totalTodos = capsule.todoItems?.length || 0;
  const completedTodos = capsule.todoItems?.filter(t => t.completed).length || 0;
  const todoProgressPct = totalTodos > 0 ? (completedTodos / totalTodos) * 100 : 0;
  const remainingTodos = sortedTodoItems.length > 3 ? sortedTodoItems.length - 3 : 0;

  function handleTouchStart(e: TouchEvent) {
    if (isAnimating) return;
    touchStartX = e.touches[0].clientX;
    touchCurrentX = touchStartX;
    isSwiping = true;
    // Close other open swiped cards
    if (swipedId && swipedId !== capsule.id) {
      dispatch("closeOthers", capsule.id);
    }
    // Reset cardOffset if it was previously snapped open for this card
    if (swipedId !== capsule.id) {
      cardOffset = 0;
    }
  }

  function handleTouchMove(e: TouchEvent) {
    if (!isSwiping || isAnimating) return;
    touchCurrentX = e.touches[0].clientX;
    const delta = touchCurrentX - touchStartX;
    // Only right swipe
    if (delta < 0 && cardOffset <= 0) {
      cardOffset = 0;
      return;
    }
    cardOffset = Math.min(delta, REVEAL_WIDTH);
    // If delta < threshold, don't prevent default (allow scroll)
    if (delta > SWIPE_THRESHOLD) {
      e.preventDefault();
    }
  }

  function handleTouchEnd() {
    if (!isSwiping || isAnimating) return;
    isSwiping = false;
    const delta = touchCurrentX - touchStartX;
    if (delta > REVEAL_WIDTH * 0.5) {
      // Snap open
      cardOffset = REVEAL_WIDTH;
      dispatch("swipeOpen", capsule.id);
    } else {
      // Snap closed
      cardOffset = 0;
      dispatch("swipeClose", capsule.id);
    }
  }

  function handleDelete(e: MouseEvent) {
    e.stopPropagation();
    isAnimating = true;
    dispatch("delete", capsule.id);
  }

  function handleTap() {
    if (cardOffset > 0) {
      cardOffset = 0;
      dispatch("swipeClose", capsule.id);
      return;
    }
    dispatch("open");
  }

  // Exposed for parent to close
  export function closeSwipe() {
    cardOffset = 0;
  }

  export function isOpen(): boolean {
    return cardOffset >= REVEAL_WIDTH;
  }
</script>

<!-- svelte-ignore a11y-no-static-element-interactions a11y-click-events-have-key-events -->
<div class="relative overflow-hidden mx-2 my-1 rounded-r-lg">
  <!-- Delete button (revealed behind card) -->
  <div
    class="absolute inset-y-0 left-0 flex items-center justify-center bg-red-500 text-white font-medium text-sm cursor-pointer select-none"
    style="width: {REVEAL_WIDTH}px;"
    on:click|stopPropagation={handleDelete}
    role="button"
    tabindex="-1"
  >
    <span class="text-lg leading-none">🗑</span>
    <span class="ml-1">删除</span>
  </div>

  <!-- Card -->
  <!-- svelte-ignore a11y-no-static-element-interactions a11y-click-events-have-key-events -->
  <div
    class="border-l-[4px] bg-card text-card-foreground shadow-sm px-4 py-3 rounded-r-lg cursor-pointer relative touch-pan-y {stripeClass}"
    class:active:scale-[0.98]={cardOffset === 0}
    style="transform: translateX({cardOffset}px); transition: {isSwiping ? 'none' : 'transform 0.2s ease'};"
    role="button"
    tabindex="0"
    on:touchstart={handleTouchStart}
    on:touchmove={handleTouchMove}
    on:touchend={handleTouchEnd}
    on:click={handleTap}
    on:keydown={(e) => e.key === 'Enter' && handleTap()}
  >
    <div>
      <p class="text-sm text-foreground leading-relaxed line-clamp-3">{previewText(capsule.content)}</p>
      {#if capsule.todoItems?.length}
        <div class="mt-2 space-y-1">
          <div class="flex items-center gap-2">
            <div class="flex-1 h-1.5 rounded-full bg-muted overflow-hidden">
              <div class="h-full bg-[var(--md-orange)] rounded-full transition-all" style="width: {todoProgressPct}%"></div>
            </div>
            <span class="text-[10px] text-muted-foreground font-medium">{completedTodos}/{totalTodos}</span>
          </div>
          <div class="space-y-0.5">
            {#each todoPreview as item}
              <div class="flex items-center gap-1.5 text-xs {item.completed ? 'text-muted-foreground line-through' : 'text-foreground'}">
                <span class="text-[10px]">{item.completed ? '☑' : '☐'}</span>
                <span class="truncate">{item.text}</span>
              </div>
            {/each}
            {#if remainingTodos > 0}
              <div class="text-[10px] text-muted-foreground pl-4">+{remainingTodos} 更多</div>
            {/if}
          </div>
        </div>
      {/if}
      <div class="flex items-center gap-2 mt-1.5 text-xs text-muted-foreground">
        <span>{formatTime(capsule.updatedAt)}</span>
        <span class="inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold {typeClass}">{capsule.capsuleType}</span>
      </div>
    </div>
    {#if capsule.mediaItems?.length}
      <div class="flex gap-1 mt-2 overflow-x-auto">
        {#each capsule.mediaItems.slice(0, 3) as media}
          {#if media.uri}
            <img src={media.uri} alt="" class="w-12 h-12 rounded-md object-cover border border-border shrink-0" />
          {/if}
        {/each}
      </div>
    {/if}
  </div>
</div>

{#if cardOffset >= REVEAL_WIDTH}
  <style>
    :global(.active\:scale-\[0\.98\]:active) {
      transform: scale(0.98);
    }
  </style>
{/if}
```

- [ ] **Step 2: Update CapsuleList.svelte to manage swipe state and deletion**

```svelte
<script lang="ts">
  import { filteredGroups, removeCapsuleFromGroups } from "../stores/capsuleStore";
  import { Native } from "../bridge/native";
  import CapsuleCard from "./CapsuleCard.svelte";

  let swipedId: string | null = null;
  let deletingIds = new Set<string>();

  function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr);
    const now = new Date();
    const yesterday = new Date(now);
    yesterday.setDate(yesterday.getDate() - 1);
    if (dateStr === now.toISOString().slice(0, 10)) return "今天";
    if (dateStr === yesterday.toISOString().slice(0, 10)) return "昨天";
    return d.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
  }

  function navToEditor(id: string) {
    location.hash = `#/editor/${id}`;
  }

  function handleSwipeOpen(id: string) {
    swipedId = id;
  }

  function handleSwipeClose() {
    swipedId = null;
  }

  function handleCloseOthers(id: string) {
    swipedId = id;
  }

  async function handleDelete(id: string) {
    deletingIds.add(id);
    deletingIds = new Set(deletingIds);
    // Animate out
    setTimeout(() => {
      Native.deleteCapsule(id);
      removeCapsuleFromGroups(id);
      deletingIds.delete(id);
      deletingIds = new Set(deletingIds);
      swipedId = null;
    }, 300);
  }
</script>

{#each $filteredGroups as group (group.date)}
  <div class="mb-4">
    <h3 class="text-xs font-semibold text-muted-foreground uppercase tracking-wide px-4 pb-1">{formatDateLabel(group.date)}</h3>
    {#each group.capsules as capsule (capsule.id)}
      <div
        class="transition-all duration-300"
        class:opacity-0={deletingIds.has(capsule.id)}
        class:-translate-x-full={deletingIds.has(capsule.id)}
      >
        <CapsuleCard
          {capsule}
          {swipedId}
          on:open={() => navToEditor(capsule.id)}
          on:swipeOpen={(e) => handleSwipeOpen(e.detail)}
          on:swipeClose={handleSwipeClose}
          on:closeOthers={(e) => handleCloseOthers(e.detail)}
          on:delete={(e) => handleDelete(e.detail)}
        />
      </div>
    {/each}
  </div>
{:else}
  <div class="px-6 py-12 text-center text-muted-foreground">
    <p>暂无胶囊。</p>
    <p class="text-xs mt-2 text-muted-foreground/70">按下音量键开始记录。</p>
  </div>
{/each}
```

- [ ] **Step 3: Build SPA**

Run: `cd app/src/web && npm run build`
Expected: Build succeeds

- [ ] **Step 4: Commit**

```bash
jj describe -m "feat(web): add swipe-to-delete gesture on CapsuleCard"
```

### Task 6: Add recycle bin entry on Home page

**Files:**
- Modify: `app/src/web/src/routes/Home.svelte` (add recycle bin link)

- [ ] **Step 1: Add recycle bin entry**

Add to the header area (after the settings button, around line 103):

```svelte
<button
  class="text-primary-foreground/80 hover:text-primary-foreground text-sm bg-transparent border-none cursor-pointer"
  on:click={() => location.hash = '#/recycle'}
>回收站</button>
```

Change the existing header buttons section from:
```svelte
<div class="flex items-center gap-2">
  <button class="text-primary-foreground/80 hover:text-primary-foreground text-sm bg-transparent border-none cursor-pointer" on:click={openSettings}>设置</button>
</div>
```
to:
```svelte
<div class="flex items-center gap-2">
  <button class="text-primary-foreground/80 hover:text-primary-foreground text-sm bg-transparent border-none cursor-pointer" on:click={() => location.hash = '#/recycle'}>回收站</button>
  <button class="text-primary-foreground/80 hover:text-primary-foreground text-sm bg-transparent border-none cursor-pointer" on:click={openSettings}>设置</button>
</div>
```

- [ ] **Step 2: Build SPA**

Run: `cd app/src/web && npm run build`
Expected: Build succeeds

- [ ] **Step 3: Commit**

```bash
jj describe -m "feat(web): add recycle bin entry in Home header"
```

### Task 7: Create RecycleBin page

**Files:**
- Create: `app/src/web/src/routes/RecycleBin.svelte`

- [ ] **Step 1: Create RecycleBin page**

```svelte
<script lang="ts">
  import { onMount } from "svelte";
  import { loadArchivedDates, archivedDateGroups, removeArchivedCapsuleFromGroups } from "../stores/capsuleStore";
  import { Native } from "../bridge/native";
  import CapsuleCard from "../components/CapsuleCard.svelte";

  let confirmClear = false;
  let loading = true;

  onMount(async () => {
    await loadArchivedDates();
    loading = false;
  });

  function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr);
    const now = new Date();
    const yesterday = new Date(now);
    yesterday.setDate(yesterday.getDate() - 1);
    if (dateStr === now.toISOString().slice(0, 10)) return "今天";
    if (dateStr === yesterday.toISOString().slice(0, 10)) return "昨天";
    return d.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
  }

  function goBack() {
    location.hash = "#/home";
  }

  function handleRestore(id: string) {
    Native.restoreCapsule(id);
    removeArchivedCapsuleFromGroups(id);
  }

  function handlePermanentDelete(id: string) {
    Native.permanentlyDeleteCapsule(id);
    removeArchivedCapsuleFromGroups(id);
  }

  async function handleClearAll() {
    await Native.permanentlyDeleteAllArchived();
    archivedDateGroups.set([]);
    confirmClear = false;
  }
</script>

<div class="flex flex-col h-full min-h-[100dvh] bg-background">
  <header class="bg-destructive text-destructive-foreground px-4 pt-[max(16px,env(safe-area-inset-top))] pb-4">
    <div class="flex items-center justify-between">
      <button class="text-destructive-foreground/80 hover:text-destructive-foreground text-sm bg-transparent border-none cursor-pointer" on:click={goBack}>&lt; 返回</button>
      <h1 class="text-lg font-bold">回收站</h1>
      <div class="w-12"></div><!-- spacer -->
    </div>
  </header>

  <main class="flex-1 min-h-0 overflow-y-auto">
    {#if loading}
      <div class="px-6 py-12 text-center text-muted-foreground">
        <p>加载中...</p>
      </div>
    {:else if $archivedDateGroups.length === 0}
      <div class="px-6 py-12 text-center text-muted-foreground">
        <p>回收站为空。</p>
        <button class="text-sm text-primary underline bg-transparent border-none cursor-pointer mt-2" on:click={goBack}>返回主页</button>
      </div>
    {:else}
      {#each $archivedDateGroups as group (group.date)}
        <div class="mb-4">
          <h3 class="text-xs font-semibold text-muted-foreground uppercase tracking-wide px-4 pb-1 pt-3">{formatDateLabel(group.date)}</h3>
          {#each group.capsules as capsule (capsule.id)}
            <div class="relative mx-2 my-1 rounded-r-lg bg-card text-card-foreground shadow-sm border-l-[4px] px-4 py-3 {`md-stripe-${capsule.capsuleType.toLowerCase()}`}">
              <p class="text-sm text-foreground leading-relaxed line-clamp-2">{capsule.content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120)}</p>
              <div class="flex items-center gap-2 mt-1.5 text-xs text-muted-foreground">
                <span>{new Date(capsule.updatedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}</span>
                <span class="inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold {`md-chip-${capsule.capsuleType.toLowerCase()}`}">{capsule.capsuleType}</span>
              </div>
              <!-- Actions -->
              <div class="flex gap-2 mt-2">
                <button
                  class="flex-1 text-xs rounded-md bg-primary text-primary-foreground py-1.5 px-3 border-none cursor-pointer hover:bg-primary/90"
                  on:click={() => handleRestore(capsule.id)}
                >恢复</button>
                <button
                  class="flex-1 text-xs rounded-md bg-destructive text-destructive-foreground py-1.5 px-3 border-none cursor-pointer hover:bg-destructive/90"
                  on:click={() => handlePermanentDelete(capsule.id)}
                >永久删除</button>
              </div>
            </div>
          {/each}
        </div>
      {/each}

      <!-- Clear All -->
      <div class="px-4 pb-8 pt-2">
        {#if !confirmClear}
          <button
            class="w-full text-sm rounded-md border border-destructive text-destructive bg-transparent py-2 px-4 cursor-pointer hover:bg-destructive/10"
            on:click={() => confirmClear = true}
          >清空回收站</button>
        {:else}
          <div class="space-y-2">
            <p class="text-sm text-center text-muted-foreground">确定要永久删除所有已归档的胶囊吗？此操作不可撤销。</p>
            <div class="flex gap-2">
              <button
                class="flex-1 text-sm rounded-md bg-destructive text-destructive-foreground py-2 px-4 border-none cursor-pointer hover:bg-destructive/90"
                on:click={handleClearAll}
              >确认清空</button>
              <button
                class="flex-1 text-sm rounded-md border border-input bg-background py-2 px-4 cursor-pointer hover:bg-accent"
                on:click={() => confirmClear = false}
              >取消</button>
            </div>
          </div>
        {/if}
      </div>
    {/if}
  </main>
</div>
```

- [ ] **Step 2: Build SPA**

Run: `cd app/src/web && npm run build`
Expected: Build succeeds

- [ ] **Step 3: Commit**

```bash
jj describe -m "feat(web): create RecycleBin page with restore and permanent delete"
```

### Task 8: Add /recycle route in main.ts

**Files:**
- Modify: `app/src/web/src/main.ts` (add route for RecycleBin)

- [ ] **Step 1: Add import and route**

Add import at top (~line 7):
```typescript
import RecycleBin from "./routes/RecycleBin.svelte";
```

Add route after `/capture` block (~line 53):
```typescript
} else if (route === "/recycle") {
    current = new RecycleBin({ target: app });
}
```

- [ ] **Step 2: Build SPA**

Run: `cd app/src/web && npm run build`
Expected: Build succeeds

- [ ] **Step 3: Commit**

```bash
jj describe -m "feat(web): add /recycle route"
```

### Task 9: Build and test on device

**Files:**
- All modified files from Tasks 1-8

- [ ] **Step 1: Build SPA**

Run: `cd app/src/web && npm run build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: Build full APK**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Install and test on connected device**

Run: `adb install -r app/build/outputs/apk/debug/app-debug.apk` (if device connected) or open Android Studio and deploy.

Test checklist:
1. Swipe a card right → delete button appears → click → card animates out → disappears from list
2. Swipe left (less than 50%) → snaps back
3. Tap card while swiped open → snaps closed (no navigation)
4. Navigate to recycle bin (header link) → see deleted capsules
5. Click "恢复" → card disappears → check home page → capsule is back
6. Click "永久删除" on an archived capsule → card disappears
7. Click "清空回收站" → confirm → all archived capsules gone
8. Recycle bin empty state shows

- [ ] **Step 4: Commit final state**

```bash
jj describe -m "feat: swipe-delete on home cards and recycle bin page"
```

## Self-Review Checklist

1. **Spec coverage**: ✓ swipe gesture (Task 5), ✓ delete button (Task 5), ✓ recycle bin page (Task 7), ✓ restore (Task 7), ✓ permanent delete (Task 7), ✓ clear all (Tasks 1-2, 7), ✓ navigation entry (Task 6), ✓ routing (Task 8)
2. **No placeholders**: All steps have complete code
3. **Type consistency**: Method names match across layers — `permanentlyDeleteAllArchived()` in Kotlin → `permanentlyDeleteAllArchived()` in JS bridge → `permanentlyDeleteAllArchived()` in Native calls
