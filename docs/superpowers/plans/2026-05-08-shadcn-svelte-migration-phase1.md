# shadcn-svelte Migration Phase 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Migrate the MindDump Svelte SPA from Svelte 4 to Svelte 5, introduce shadcn-svelte style UI components, add dark mode support, and refactor capsule type styling into Badge variants.

**Architecture:** Phase 1 focuses on framework upgrade and component library introduction while keeping the existing Vite SPA architecture and svelte/store pattern. No SvelteKit migration yet. shadcn-svelte components are manually sourced from the registry (no CLI) and adapted to run with Tailwind v3.

**Tech Stack:** Svelte 5, Vite 5, Tailwind CSS 3, bits-ui, tailwind-variants, clsx/tailwind-merge

---

## File Map

### Files to modify
| File | Change |
|------|--------|
| `app/src/web/package.json` | Upgrade svelte/vite-plugin; add bits-ui, tailwind-variants |
| `app/src/web/svelte.config.js` | Add Svelte 5 `compilerOptions` |
| `app/src/web/src/main.ts` | Switch to Svelte 5 `mount()`/`unmount()` API |
| `app/src/web/src/styles/global.css` | Add `.dark` HSL variables |
| `app/src/web/src/styles/capsule-types.css` | Delete (replaced by Badge variants) |
| `app/src/web/src/lib/components/ui/badge/badge.svelte` | Add capsule type variants |
| `app/src/web/src/components/CapsuleTypePicker.svelte` | Migrate to Svelte 5 + Badge, callback props |
| `app/src/web/src/components/CapsuleCard.svelte` | Migrate to Svelte 5 + Badge, callback props |
| `app/src/web/src/components/CapsuleList.svelte` | Migrate to Svelte 5, callback props |
| `app/src/web/src/components/QuickInputBar.svelte` | Migrate to Svelte 5, callback props |
| `app/src/web/src/components/EditorToolbar.svelte` | Migrate to Svelte 5, callback props |
| `app/src/web/src/components/AttachmentTray.svelte` | Migrate to Svelte 5, callback props |
| `app/src/web/src/components/TodoSection.svelte` | Migrate to Svelte 5, callback props |
| `app/src/web/src/components/RichMarkdownField.svelte` | Migrate to Svelte 5, callback props |
| `app/src/web/src/routes/Home.svelte` | Migrate to Svelte 5 (on:click → onclick, $: → local state) |
| `app/src/web/src/routes/Editor.svelte` | Migrate to Svelte 5, callback props for child events |
| `app/src/web/src/routes/Settings.svelte` | Migrate to Svelte 5 (on:click → onclick) |
| `app/src/web/src/routes/FnsSettings.svelte` | Migrate to Svelte 5 (on:click → onclick) |
| `app/src/web/src/routes/RecycleBin.svelte` | Migrate to Svelte 5 (on:click → onclick) |
| `app/src/web/src/routes/Capture.svelte` | Migrate to Svelte 5 (onMount) |

### Files to create
None — all shadcn-style components already exist at `src/lib/components/ui/`.

### Files to keep unchanged
| File | Reason |
|------|--------|
| `vite.config.ts` | Compatible with Svelte 5 via updated plugin |
| `postcss.config.js` | No change needed |
| `tailwind.config.js` | Compatible with Svelte 5, darkMode "class" already set |
| `tsconfig.json` | Compatible |
| `src/lib/utils.ts` | `cn()` function works as-is |
| `src/lib/components/ui/button/*` | Only need Svelte 5 syntax migration (handled by svelte-migrate) |
| `src/lib/components/ui/card/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/input/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/textarea/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/checkbox/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/dialog/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/label/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/scroll-area/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/select/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/switch/*` | Only need Svelte 5 syntax migration |
| `src/lib/components/ui/separator/*` | Only need Svelte 5 syntax migration |
| `src/stores/capsuleStore.ts` | Keep svelte/store (Svelte 5 compatible) |
| `src/stores/editorStore.ts` | Keep svelte/store (Svelte 5 compatible) |
| `src/bridge/native.ts` | Pure TS, no framework dependency |
| `src/stores/appStore.ts` | Keep svelte/store (if exists) |

---

### Task 1: Upgrade Dependencies

**Files:**
- Modify: `app/src/web/package.json`

- [ ] **Step 1: Update package.json with Svelte 5 + shadcn dependencies**

Replace the content of `package.json`:

```json
{
  "name": "minddump-web",
  "private": true,
  "version": "1.0.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "preview": "vite preview",
    "check": "svelte-check --tsconfig ./tsconfig.json"
  },
  "devDependencies": {
    "@sveltejs/vite-plugin-svelte": "^5.0.0",
    "@tailwindcss/typography": "^0.5.19",
    "autoprefixer": "^10.5.0",
    "postcss": "^8.5.13",
    "svelte": "^5.0.0",
    "svelte-check": "^4.0.0",
    "tailwindcss": "^3.4.19",
    "typescript": "^5.3.0",
    "vite": "^5.4.0"
  },
  "dependencies": {
    "bits-ui": "^1.0.0",
    "clsx": "^2.1.1",
    "lucide-svelte": "^0.460.0",
    "tailwind-merge": "^3.5.0",
    "tailwind-variants": "^0.3.0",
    "tailwindcss-animate": "^1.0.7"
  }
}
```

Key version changes:
- `svelte`: `^4.2.0` → `^5.0.0`
- `@sveltejs/vite-plugin-svelte`: `^3.0.0` → `^5.0.0`
- `svelte-check`: `^3.6.0` → `^4.0.0`
- `lucide-svelte`: `^1.0.1` → `^0.460.0` (Svelte 5 compatible version)
- New: `bits-ui`, `tailwind-variants`

- [ ] **Step 2: Install updated dependencies**

Run:
```bash
cd app/src/web && npm install
```

Expected: no errors, `node_modules` updated with Svelte 5, bits-ui, etc.

- [ ] **Step 3: Update svelte.config.js for Svelte 5**

Modify `app/src/web/svelte.config.js`:

```js
import { vitePreprocess } from "@sveltejs/vite-plugin-svelte";

export default {
  preprocess: vitePreprocess(),
  compilerOptions: {
    compatibility: {
      componentApi: 4,  // Keep `new Component()` working during migration
    },
  },
};
```

Note: `compilerOptions.compatibility.componentApi: 4` allows the old `new Component({target})` API to keep working in main.ts during the transition. We'll update main.ts in Task 3.

- [ ] **Step 4: Commit**

```bash
git add app/src/web/package.json app/src/web/package-lock.json app/src/web/svelte.config.js
git commit -m "chore: upgrade to Svelte 5, add bits-ui and tailwind-variants"
```

---

### Task 2: Run svelte-migrate

- [ ] **Step 1: Run the official migration tool**

Run:
```bash
cd app/src/web && npx sv migrate svelte-5
```

Expected: All `.svelte` files and `.ts` files are scanned and modified. The tool handles:
- `on:click` → `onclick`
- `on:click|stopPropagation` → event modifier migration
- `export let` → `$props()`
- `$: name = expr` → `$derived(expr)` (for pure derivations)
- `$: { ... }` → `$effect(() => { ... })` (for side effects)
- `<slot />` → `{@render children()}`
- `$$slots` → snippet checks
- `$$props.class` → `class` in `$props()`
- `createEventDispatcher` → stays as-is (deprecated but still works)
- `svelte/store` → stays as-is (still compatible)
- `$store` auto-subscriptions → stays as-is (still works)

- [ ] **Step 2: Check if migration ran successfully**

Run:
```bash
cd app/src/web && npm run check
```

Expected: May have errors. The migration tool handles ~80% but callback props, event modifiers, and some edge cases need manual fixes. Count errors and proceed to Task 3.

---

### Task 3: Manual Svelte 5 Fixes

**Files:**
- Modify: `app/src/web/src/main.ts`
- Modify: `app/src/web/src/components/EditorToolbar.svelte`
- Modify: `app/src/web/src/components/CapsuleTypePicker.svelte`
- Modify: `app/src/web/src/components/CapsuleCard.svelte`
- Modify: `app/src/web/src/components/CapsuleList.svelte`
- Modify: `app/src/web/src/components/QuickInputBar.svelte`
- Modify: `app/src/web/src/components/AttachmentTray.svelte`
- Modify: `app/src/web/src/components/TodoSection.svelte`
- Modify: `app/src/web/src/components/RichMarkdownField.svelte`
- Modify: `app/src/web/src/routes/Editor.svelte`
- Modify: `app/src/web/src/routes/Home.svelte`
- Modify: `app/src/web/src/routes/Settings.svelte`
- Modify: `app/src/web/src/routes/FnsSettings.svelte`
- Modify: `app/src/web/src/routes/RecycleBin.svelte`

#### 3a: Update main.ts to use mount/unmount

- [ ] **Step 1: Rewrite main.ts with Svelte 5 mount API**

Replace `app/src/web/src/main.ts`:

```typescript
import { mount, unmount } from "svelte";
import "./styles/global.css";
import "./styles/capsule-types.css";
import Home from "./routes/Home.svelte";
import Editor from "./routes/Editor.svelte";
import Capture from "./routes/Capture.svelte";
import Settings from "./routes/Settings.svelte";
import FnsSettings from "./routes/FnsSettings.svelte";
import RecycleBin from "./routes/RecycleBin.svelte";

let $uuid: () => string;
try {
  $uuid = crypto.randomUUID.bind(crypto);
} catch {
  $uuid = () =>
    "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      return (c === "x" ? r : (r & 0x3) | 0x8).toString(16);
    });
}

let current: ReturnType<typeof mount> | null = null;

function parseHash(): { route: string; params: URLSearchParams } {
  const raw = location.hash.replace(/^#/, "") || "/home";
  const [path, qs] = raw.split("?");
  return { route: path, params: new URLSearchParams(qs || "") };
}

function mountRoute() {
  const app = document.getElementById("app");
  if (!app) return;
  const { route, params } = parseHash();

  if (current) {
    unmount(current);
    current = null;
  }
  app.innerHTML = "";

  if (route === "/home" || route === "/" || route === "") {
    current = mount(Home, { target: app });
  } else if (route === "/settings") {
    current = mount(Settings, { target: app });
  } else if (route === "/settings/fns") {
    current = mount(FnsSettings, { target: app });
  } else if (route.startsWith("/editor/")) {
    const id = route.split("/editor/")[1];
    current = mount(Editor, { target: app, props: { capsuleId: id } });
  } else if (route === "/recycle") {
    current = mount(RecycleBin, { target: app });
  } else if (route === "/capture") {
    const source = params.get("source") || "home";
    const traceId = params.get("traceId") || $uuid();
    current = mount(Capture, { target: app, props: { source, traceId } });
  } else {
    current = mount(Home, { target: app });
  }
}

window.addEventListener("hashchange", mountRoute);
mountRoute();
```

Key changes:
- `import { mount, unmount } from "svelte"` instead of `new Component()`
- `mount(Component, { target, props })` replaces `new Component({ target, props })`
- `unmount(current)` replaces `current.$destroy()`
- Route parameter `capsuleId` is now passed in `props` (same as before)
- Capture still receives `source` and `traceId` props

#### 3b: Convert createEventDispatcher → callback props

The svelte-migrate tool preserves `createEventDispatcher()`. We need to manually convert to callback props.

- [ ] **Step 2: Convert EditorToolbar.svelte to callback props**

Replace `app/src/web/src/components/EditorToolbar.svelte`:

```svelte
<script lang="ts">
  let { onback, onattach, ondone }: {
    onback?: () => void;
    onattach?: () => void;
    ondone?: () => void;
  } = $props();
</script>

<div class="flex items-center justify-between bg-primary text-primary-foreground px-4 py-2">
  <button
    class="bg-transparent border-none text-primary-foreground text-lg cursor-pointer p-1.5 rounded-md hover:bg-white/15 min-w-[44px] min-h-[44px] flex items-center justify-center"
    onclick={onback}
    aria-label="返回"
  >
    ←
  </button>
  <div class="flex items-center gap-2">
    <button
      class="bg-transparent border-none text-primary-foreground text-lg cursor-pointer p-1.5 rounded-md hover:bg-white/15 min-w-[44px] min-h-[44px]"
      onclick={onattach}
      aria-label="附件"
    >
      📎
    </button>
    <button
      class="bg-[var(--md-blue)] text-white border-none text-sm font-semibold cursor-pointer px-4 py-1.5 rounded-lg min-w-[44px] min-h-[44px]"
      onclick={ondone}
      aria-label="完成"
    >
      完成
    </button>
  </div>
</div>
```

Key changes:
- `createEventDispatcher` → `$props()` with `onback`, `onattach`, `ondone` callback props
- `on:click={...}` → `onclick={...}`
- No `<slot />` needed (icon-only component)

- [ ] **Step 3: Update Editor.svelte to use callback props for EditorToolbar**

In `app/src/web/src/routes/Editor.svelte`, replace:
```svelte
<EditorToolbar on:back={goBack} on:attach={handleAttach} on:done={goBack} />
```

With:
```svelte
<EditorToolbar onback={goBack} onattach={handleAttach} ondone={goBack} />
```

- [ ] **Step 4: Convert CapsuleTypePicker.svelte to callback props**

Replace `app/src/web/src/components/CapsuleTypePicker.svelte`:

```svelte
<script lang="ts">
  let { compact = false, selected = "ALL", onchange }: {
    compact?: boolean;
    selected?: string;
    onchange?: (value: string) => void;
  } = $props();

  const types = ["ALL", "RED", "ORANGE", "BLUE", "GREEN", "YELLOW"];

  const chipColors: Record<string, string> = {
    ALL: "bg-secondary text-secondary-foreground",
    RED: "bg-[var(--md-red)] text-white",
    ORANGE: "bg-[var(--md-orange)] text-white",
    BLUE: "bg-[var(--md-blue)] text-white",
    GREEN: "bg-[var(--md-green)] text-white",
    YELLOW: "bg-[var(--md-yellow)] text-white",
  };

  function select(t: string) {
    onchange?.(t);
  }
</script>

<div class="flex gap-1.5 px-4 py-2 overflow-x-auto {compact ? 'px-2 py-1' : ''}">
  {#each types as t}
    <button
      class="inline-flex items-center rounded-full px-3 py-1.5 text-xs font-semibold whitespace-nowrap border-none cursor-pointer transition-all {chipColors[t]} {selected === t ? 'opacity-100 ring-2 ring-ring ring-offset-1' : 'opacity-60 hover:opacity-85'}"
      onclick={() => select(t)}
    >
      {t === "ALL" ? "全部" : t}
    </button>
  {/each}
</div>
```

Key changes:
- `export let` → `$props()`
- `createEventDispatcher` → `onchange` callback prop
- `on:click` → `onclick`

- [ ] **Step 5: Update Editor.svelte and QuickInputBar.svelte CapsuleTypePicker usage**

In `app/src/web/src/routes/Editor.svelte`, replace:
```svelte
<CapsuleTypePicker compact selected={$capsuleType} on:change={handleTypeChange} />
```

With:
```svelte
<CapsuleTypePicker compact selected={$capsuleType} onchange={(v) => capsuleType.set(v)} />
```

In `app/src/web/src/components/QuickInputBar.svelte`, replace:
```svelte
<CapsuleTypePicker compact selected={capsuleTypeValue} on:change={(e) => capsuleTypeValue = e.detail} />
```

With:
```svelte
<CapsuleTypePicker compact selected={capsuleTypeValue} onchange={(v) => capsuleTypeValue = v} />
```

- [ ] **Step 6: Convert CapsuleCard.svelte to callback props**

Replace the script section of `app/src/web/src/components/CapsuleCard.svelte`:

```svelte
<script lang="ts">
  import type { CapsuleItem } from "../stores/capsuleStore";

  let { capsule, swipedId = null, onopen, ondelete, onswipeOpen, onswipeClose }: {
    capsule: CapsuleItem;
    swipedId?: string | null;
    onopen?: () => void;
    ondelete?: (id: string) => void;
    onswipeOpen?: (id: string) => void;
    onswipeClose?: () => void;
  } = $props();

  const stripeClass = `md-stripe-${capsule.capsuleType.toLowerCase()}`;
  const typeClass = `md-chip-${capsule.capsuleType.toLowerCase()}`;
  const REVEAL_WIDTH = 80;

  let touchStartX = 0;
  let touchCurrentX = 0;
  let isSwiping = false;
  let cardOffset = $state(0);
  let isAnimatingOut = $state(false);

  function formatTime(ts: number): string {
    const d = new Date(ts);
    return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }

  function previewText(content: string): string {
    return content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120);
  }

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

  // Close if another card was swiped open
  $effect(() => {
    if (swipedId !== capsule.id && cardOffset > 0) {
      cardOffset = 0;
    }
  });

  function handleTouchStart(e: TouchEvent) {
    if (isAnimatingOut) return;
    touchStartX = e.touches[0].clientX;
    touchCurrentX = touchStartX;
    isSwiping = true;
  }

  function handleTouchMove(e: TouchEvent) {
    if (!isSwiping || isAnimatingOut) return;
    touchCurrentX = e.touches[0].clientX;
    const delta = touchCurrentX - touchStartX;
    if (delta <= 0 && cardOffset <= 0) {
      cardOffset = 0;
      return;
    }
    const newOffset = Math.min(delta, REVEAL_WIDTH);
    if (newOffset > 0 && newOffset !== cardOffset) {
      e.preventDefault();
    }
    cardOffset = Math.max(0, newOffset);
  }

  function handleTouchEnd() {
    if (!isSwiping || isAnimatingOut) return;
    isSwiping = false;
    const delta = touchCurrentX - touchStartX;
    if (delta > REVEAL_WIDTH * 0.5) {
      cardOffset = REVEAL_WIDTH;
      onswipeOpen?.(capsule.id);
    } else {
      cardOffset = 0;
      onswipeClose?.();
    }
  }

  function handleDelete(e: MouseEvent) {
    e.stopPropagation();
    isAnimatingOut = true;
    ondelete?.(capsule.id);
  }

  function handleTap() {
    if (cardOffset > 0) {
      cardOffset = 0;
      onswipeClose?.();
      return;
    }
    if (!isAnimatingOut) {
      onopen?.();
    }
  }
</script>
```

Then in the template section of CapsuleCard.svelte, update all `on:click` → `onclick` and `on:touchstart|nonpassive` → `ontouchstart` (event modifiers like `|nonpassive` need manual handling in Svelte 5):

For the container div:
```svelte
<div
  class="relative overflow-hidden mx-2 my-1 rounded-r-lg"
  class:deleting={isAnimatingOut}
  ontouchstart={handleTouchStart}
  ontouchmove={handleTouchMove}
  ontouchend={handleTouchEnd}
>
```

For the delete button div:
```svelte
<div
  class="absolute inset-y-0 left-0 flex items-center justify-center bg-red-500 text-white font-medium text-sm cursor-pointer select-none rounded-l-lg"
  style="width: {REVEAL_WIDTH}px;"
  onclick={handleDelete}
  role="button"
  tabindex="-1"
>
```

For the card div:
```svelte
<!-- svelte-ignore a11y_no_static_element_interactions a11y_click_events_have_key_events -->
<div
  class="border-l-[4px] bg-card text-card-foreground shadow-sm px-4 py-3 rounded-r-lg cursor-pointer relative {stripeClass}"
  class:active-scale={cardOffset === 0}
  style="transform: translateX({cardOffset}px); transition: {isSwiping ? 'none' : 'transform 0.25s ease'};"
  role="button"
  tabindex="0"
  onclick={handleTap}
  onkeydown={(e) => e.key === 'Enter' && handleTap()}
>
```

Note: In Svelte 5, accessibility warnings use underscores (`a11y_no_static_element_interactions`) instead of hyphens (`a11y-no-static-element-interactions`).

- [ ] **Step 7: Update CapsuleList.svelte to use callback props**

Replace `app/src/web/src/components/CapsuleList.svelte`:

```svelte
<script lang="ts">
  import { filteredGroups, removeCapsuleFromGroups } from "../stores/capsuleStore";
  import { Native } from "../bridge/native";
  import CapsuleCard from "./CapsuleCard.svelte";

  let swipedId: string | null = $state(null);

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
    if (swipedId) return;
    location.hash = `#/editor/${id}`;
  }

  function handleSwipeOpen(id: string) {
    swipedId = id;
  }

  function handleSwipeClose() {
    swipedId = null;
  }

  function handleDelete(id: string) {
    Native.deleteCapsule(id);
    removeCapsuleFromGroups(id);
    swipedId = null;
  }
</script>

{#each $filteredGroups as group (group.date)}
  <div class="mb-4">
    <h3 class="text-xs font-semibold text-muted-foreground uppercase tracking-wide px-4 pb-1">{formatDateLabel(group.date)}</h3>
    {#each group.capsules as capsule (capsule.id)}
      <CapsuleCard
        {capsule}
        swipedId={swipedId}
        onopen={() => navToEditor(capsule.id)}
        onswipeOpen={(id) => handleSwipeOpen(id)}
        onswipeClose={handleSwipeClose}
        ondelete={(id) => handleDelete(id)}
      />
    {/each}
  </div>
{:else}
  <div class="px-6 py-12 text-center text-muted-foreground">
    <p>暂无胶囊。</p>
    <p class="text-xs mt-2 text-muted-foreground/70">按下音量键开始记录。</p>
  </div>
{/each}
```

Key changes:
- `let swipedId` → `let swipedId = $state(null)`
- `on:open={fn}` → `onopen={fn}`
- `on:swipeOpen={(e) => ...}` → `onswipeOpen={(id) => ...}`
- `on:swipeClose` → `onswipeClose`
- `on:delete` → `ondelete`

- [ ] **Step 8: Convert remaining dispatch-based components**

For each component below, apply the same pattern:
1. Remove `createEventDispatcher` import
2. Add `$props()` with callback props
3. Replace `dispatch("eventName", payload)` with `oneventName?.(payload)`
4. Replace `on:event="handler"` in parent consumers with `onevent={handler}`

**AttachmentTray.svelte:**
```svelte
<script lang="ts">
  import type { MediaItemJson } from "../stores/capsuleStore";

  let { items = [], onremove, onadd }: {
    items?: MediaItemJson[];
    onremove?: (idx: number) => void;
    onadd?: () => void;
  } = $props();
</script>

<div class="flex flex-wrap gap-2">
  {#each items as media, idx (idx)}
    <div class="relative w-14 h-14">
      <img src={media.uri} alt={media.fileName} class="w-full h-full object-cover rounded-lg" />
      <button
        class="absolute -top-1.5 -right-1.5 w-5 h-5 rounded-full bg-destructive text-destructive-foreground border-none text-[10px] cursor-pointer flex items-center justify-center"
        onclick={() => onremove?.(idx)}
        aria-label="移除"
      >
        ×
      </button>
    </div>
  {/each}
  <button
    class="w-14 h-14 rounded-lg border-2 border-dashed border-border bg-transparent text-muted-foreground text-2xl cursor-pointer shrink-0 hover:bg-muted/50 flex items-center justify-center"
    onclick={() => onadd?.()}
  >
    +
  </button>
</div>
```

**TodoSection.svelte:**
```svelte
<script lang="ts">
  import type { TodoItemJson } from "../stores/capsuleStore";

  let { items = [], onadd, ontoggle, onremove, onreorder, ontextChange, onblur }: {
    items?: TodoItemJson[];
    onadd?: () => void;
    ontoggle?: (idx: number) => void;
    onremove?: (idx: number) => void;
    onreorder?: (from: number, to: number) => void;
    ontextChange?: (detail: { idx: number; text: string }) => void;
    onblur?: (detail: { idx: number; text: string }) => void;
  } = $props();

  function toggle(idx: number) {
    ontoggle?.(idx);
  }

  function remove(idx: number) {
    onremove?.(idx);
  }

  function textChange(idx: number, e: Event) {
    const target = e.target as HTMLInputElement;
    ontextChange?.({ idx, text: target.value });
  }

  function handleBlur(idx: number, e: Event) {
    const target = e.target as HTMLInputElement;
    onblur?.({ idx, text: target.value });
  }
</script>

<div class="space-y-1">
  {#each items as item, idx}
    <div class="flex items-center gap-2 py-1">
      <input
        type="checkbox"
        checked={item.completed}
        onchange={() => toggle(idx)}
        class="accent-[var(--md-orange)] h-5 w-5 shrink-0"
      />
      <input
        type="text"
        value={item.text}
        oninput={(e) => textChange(idx, e)}
        onblur={(e) => handleBlur(idx, e)}
        class="flex-1 bg-transparent border-none outline-none text-sm text-foreground {item.completed ? 'line-through text-muted-foreground' : ''}"
      />
      <button
        class="bg-transparent border-none text-muted-foreground hover:text-destructive text-lg cursor-pointer px-1"
        onclick={() => remove(idx)}
        aria-label="删除"
      >
        ×
      </button>
    </div>
  {/each}
  <button
    class="w-full text-center text-xs text-muted-foreground bg-transparent border border-dashed border-border rounded-lg py-2 mt-2 cursor-pointer hover:bg-muted"
    onclick={() => onadd?.()}
  >
    + 添加任务
  </button>
</div>
```

**RichMarkdownField.svelte:**
Convert `createEventDispatcher` → `onchange` callback prop. The contenteditable div handles `oninput`. In Svelte 5:
```svelte
<script lang="ts">
  let { initialMarkdown = "", placeholder = "", onchange }: {
    initialMarkdown?: string;
    placeholder?: string;
    onchange?: (detail: { markdown: string }) => void;
  } = $props();

  let editorRef: HTMLDivElement | undefined = $state();

  function handleInput() {
    if (editorRef) {
      onchange?.({ markdown: editorRef.innerHTML });
    }
  }
</script>
```

(Replace all `on:input` → `oninput` in the template accordingly.)

**QuickInputBar.svelte:**
Convert `createEventDispatcher` → `onsaved` callback prop:
```svelte
// In script, replace dispatch("saved") with onsaved?.()
let { onsaved }: { onsaved?: () => void } = $props();

// In save handler:
async function handleSave() {
  // ...existing save logic...
  onsaved?.();
}
```

Replace all `on:click` → `onclick` and `on:change` → `onchange` in the template.

- [ ] **Step 9: Update Editor.svelte child event bindings**

In `app/src/web/src/routes/Editor.svelte`, replace all `on:event` bindings with callback props:

```svelte
<div class="flex-1 overflow-y-auto px-4 py-4 space-y-4">
  <CapsuleTypePicker compact selected={$capsuleType} onchange={(v) => capsuleType.set(v)} />
  <RichMarkdownField
    initialMarkdown={$markdown}
    placeholder="开始写作..."
    onchange={handleMarkdownChange}
  />
  <AttachmentTray items={$mediaItems} onremove={handleRemoveMedia} onadd={handleAttach} />

  {#if $capsuleType === "ORANGE"}
    <TodoSection
      items={$capsule?.todoItems || []}
      onadd={handleAddTodo}
      ontoggle={handleToggleTodo}
      onremove={handleRemoveTodo}
      ontextChange={handleTodoTextChange}
      onblur={handleTodoBlur}
      onreorder={handleReorderTodo}
    />
  {/if}
</div>
```

- [ ] **Step 10: Fix svelte-ignore comments in all files**

Svelte 5 uses underscores in a11y ignore comments:
- `<!-- svelte-ignore a11y-no-static-element-interactions -->` → `<!-- svelte-ignore a11y_no_static_element_interactions -->`
- `<!-- svelte-ignore a11y-click-events-have-key-events -->` → `<!-- svelte-ignore a11y_click_events_have_key_events -->`

Search for all occurrences and update:
```bash
grep -rn "a11y-" app/src/web/src/ --include="*.svelte" | grep "svelte-ignore"
```

Replace each hyphenated ignore with underscore variant.

#### 3c: Convert $: reactive declarations

- [ ] **Step 11: Find and fix all remaining $: uses**

```bash
grep -rn "^\s*\$:" app/src/web/src/ --include="*.svelte" | grep -v node_modules
```

The svelte-migrate tool should have already handled these, but verify:
- Pure computed values → `$derived()`
- Side-effect blocks → `$effect(() => { ... })`

Check `Home.svelte` specifically for:
```svelte
$: showBanner = !bannerDismissed && $permissions && hasPermissionIssues($permissions);
```
This should become:
```svelte
let showBanner = $derived(!bannerDismissed && $permissions && hasPermissionIssues($permissions));
```

- [ ] **Step 12: Run svelte-check to verify all errors are fixed**

```bash
cd app/src/web && npm run check
```

Expected: 0 errors. (Warnings about deprecated `svelte/store` usage or `createEventDispatcher` are acceptable.)

- [ ] **Step 13: Commit**

```bash
git add app/src/web/src/
git commit -m "refactor: migrate to Svelte 5 syntax and callback props"
```

---

### Task 4: Add Dark Mode Theme

**Files:**
- Modify: `app/src/web/src/styles/global.css`

- [ ] **Step 1: Add .dark HSL variables to global.css**

Append after the `:root` block in `app/src/web/src/styles/global.css`:

```css
.dark {
  --background: 20 14% 8%;
  --foreground: 40 19% 94%;
  --card: 20 14% 10%;
  --card-foreground: 40 19% 94%;
  --popover: 20 14% 10%;
  --popover-foreground: 40 19% 94%;
  --primary: 40 19% 94%;
  --primary-foreground: 23 16% 31%;
  --secondary: 34 8% 25%;
  --secondary-foreground: 40 19% 94%;
  --muted: 20 14% 15%;
  --muted-foreground: 34 8% 60%;
  --accent: 23 16% 40%;
  --accent-foreground: 40 19% 94%;
  --destructive: 8 47% 54%;
  --destructive-foreground: 40 19% 94%;
  --border: 20 14% 20%;
  --input: 20 14% 20%;
  --ring: 40 19% 80%;
}
```

Note: The brand colors (`--md-red`, `--md-orange`, etc.) stay the same in both modes — they are functional colors (capsule type indicators), not theme dependent.

- [ ] **Step 2: Verify dark mode works**

The tailwind config already has `darkMode: ["class"]`, so adding `class="dark"` to `<html>` should switch all shadcn components to dark mode.

Test by temporarily adding to `index.html`:
```html
<html class="dark">
```

Build and verify in Android WebView or browser:
```bash
cd app/src/web && npm run build
```

The auto-detection via `prefers-color-scheme` will be handled by the platform (Android WebView follows system dark mode).

- [ ] **Step 3: Commit**

```bash
git add app/src/web/src/styles/global.css
git commit -m "feat: add dark mode HSL theme variables"
```

---

### Task 5: Add Capsule Type Badge Variants

**Files:**
- Modify: `app/src/web/src/lib/components/ui/badge/badge.svelte`
- Delete: `app/src/web/src/styles/capsule-types.css` (replace with Badge variants)

- [ ] **Step 1: Extend Badge with capsule type variants**

Replace `app/src/web/src/lib/components/ui/badge/badge.svelte`:

```svelte
<script lang="ts">
  import { cn } from '$lib/utils.js'

  let { variant = 'default', class: className = '' }: {
    variant?: 'default' | 'secondary' | 'destructive' | 'outline' | 'red' | 'orange' | 'yellow' | 'green' | 'blue';
    class?: string;
  } = $props();
</script>

<span
  class={cn(
    "inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold transition-colors focus:outline-none focus:ring-2 focus:ring-ring focus:ring-offset-2",
    variant === 'default' && "border-transparent bg-primary text-primary-foreground",
    variant === 'secondary' && "border-transparent bg-secondary text-secondary-foreground",
    variant === 'destructive' && "border-transparent bg-destructive text-destructive-foreground",
    variant === 'outline' && "text-foreground",
    variant === 'red' && "border-transparent text-white",
    variant === 'orange' && "border-transparent text-white",
    variant === 'yellow' && "border-transparent text-white",
    variant === 'green' && "border-transparent text-white",
    variant === 'blue' && "border-transparent text-white",
    (variant === 'red') && "bg-[var(--md-red)]",
    (variant === 'orange') && "bg-[var(--md-orange)]",
    (variant === 'yellow') && "bg-[var(--md-yellow)]",
    (variant === 'green') && "bg-[var(--md-green)]",
    (variant === 'blue') && "bg-[var(--md-blue)]",
    className
  )}
>
  <slot />
</span>
```

This extends shadcn's Badge with 5 capsule-type-specific variants (`red`, `orange`, `yellow`, `green`, `blue`) that use the same brand color variables.

- [ ] **Step 2: Remove capsule-types.css**

Delete `app/src/web/src/styles/capsule-types.css` and remove its import from `main.ts`:

```bash
rm app/src/web/src/styles/capsule-types.css
```

In `main.ts`, remove the line:
```typescript
import "./styles/capsule-types.css";
```

- [ ] **Step 3: Commit**

```bash
git add app/src/web/src/lib/components/ui/badge/badge.svelte app/src/web/src/main.ts
git rm app/src/web/src/styles/capsule-types.css
git commit -m "feat: add capsule type badge variants, replace capsule-types.css"
```

---

### Task 6: Update CapsuleCard and CapsuleTypePicker to Use Badge

**Files:**
- Modify: `app/src/web/src/components/CapsuleCard.svelte`
- Modify: `app/src/web/src/components/CapsuleTypePicker.svelte`

- [ ] **Step 1: Update CapsuleCard to use Badge for type chip**

In `app/src/web/src/components/CapsuleCard.svelte`, add Badge import and replace the inline type chip:

```svelte
<script lang="ts">
  import type { CapsuleItem } from "../stores/capsuleStore";
  import Badge from "$lib/components/ui/badge/badge.svelte";

  let { capsule, swipedId = null, onopen, ondelete, onswipeOpen, onswipeClose }: {
    capsule: CapsuleItem;
    swipedId?: string | null;
    onopen?: () => void;
    ondelete?: (id: string) => void;
    onswipeOpen?: (id: string) => void;
    onswipeClose?: () => void;
  } = $props();

  // ...rest of script (from Task 3)...
```

Then replace the inline chip span (line ~160 in original):
```svelte
<span class="inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold {typeClass}">{capsule.capsuleType}</span>
```

With:
```svelte
<Badge variant={capsule.capsuleType.toLowerCase() as any}>{capsule.capsuleType}</Badge>
```

Also remove `const typeClass = ...` line from the script since it's no longer needed.

- [ ] **Step 2: Update CapsuleTypePicker to use Badge**

In `app/src/web/src/components/CapsuleTypePicker.svelte`, replace the hand-rolled button styling with Badge:

```svelte
<script lang="ts">
  import Badge from "$lib/components/ui/badge/badge.svelte";

  let { compact = false, selected = "ALL", onchange }: {
    compact?: boolean;
    selected?: string;
    onchange?: (value: string) => void;
  } = $props();

  const types = ["ALL", "RED", "ORANGE", "BLUE", "GREEN", "YELLOW"];

  const badgeVariants: Record<string, string> = {
    ALL: "secondary",
    RED: "red",
    ORANGE: "orange",
    BLUE: "blue",
    GREEN: "green",
    YELLOW: "yellow",
  };

  function select(t: string) {
    onchange?.(t);
  }
</script>

<div class="flex gap-1.5 px-4 py-2 overflow-x-auto {compact ? 'px-2 py-1' : ''}">
  {#each types as t}
    <button
      class="inline-flex items-center rounded-full px-3 py-1.5 text-xs font-semibold whitespace-nowrap border-none cursor-pointer transition-all {selected === t ? 'opacity-100 ring-2 ring-ring ring-offset-1' : 'opacity-60 hover:opacity-85'}"
      onclick={() => select(t)}
    >
      {#if t === "ALL"}
        全部
      {:else}
        <Badge variant={badgeVariants[t]} class="px-0 py-0 border-none bg-transparent text-inherit">
          {t}
        </Badge>
      {/if}
    </button>
  {/each}
</div>
```

- [ ] **Step 3: Commit**

```bash
git add app/src/web/src/components/CapsuleCard.svelte app/src/web/src/components/CapsuleTypePicker.svelte
git commit -m "refactor: use Badge component for capsule type indicators"
```

---

### Task 7: Final Verification

**Files:**
- Verify: all

- [ ] **Step 1: Run svelte-check**

```bash
cd app/src/web && npm run check
```

Expected: 0 errors, 0 warnings.

- [ ] **Step 2: Build the SPA**

```bash
cd app/src/web && npm run build
```

Expected: `bundle.js` and `bundle.css` produced in `app/src/main/assets/web/`.

- [ ] **Step 3: Build Android and verify**

```bash
./gradlew :app:assembleDebug
```

Expected: Build succeeds.

- [ ] **Step 4: Run the app on device/emulator**

Verify:
- Home page loads and renders capsule list
- Clicking a capsule opens Editor
- Capsule type picker works
- QuickInputBar save works
- Settings page renders
- Dark mode follows system theme (if device is in dark mode)
- RecycleBin page works

---
