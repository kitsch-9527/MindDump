# Todo 数据流重构 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix overlay TODO duplicate-capsule bug, unify data flow (Kotlin Repository as SSOT), strip SPA of local todo state, and add Home page todo preview.

**Architecture:** Three-module change: `:core` (repository + JSON embedding), `:service` (overlay save path), `:app` (WebView bridge + SPA). All todo CRUD originates from Kotlin side; SPA renders via JSBridge direct calls.

**Tech Stack:** Kotlin, Room, Svelte 5, JSBridge

---

### Task 1: Fix overlay explicit save creating duplicate capsules

**Files:**
- Modify: `service/src/main/java/com/minddump/service/overlay/CapsuleOverlayController.kt:113-123`
- Modify: `service/src/main/java/com/minddump/service/flashnote/FlashNoteSessionManager.kt:724-760`

- [ ] **Step 1: Rewrite `CapsuleOverlayController.performSave()` to single flush**

Replace the current two-save sequence with a single flush + close flow:

```kotlin
// CapsuleOverlayController.kt lines 113-123
private fun performSave() {
    scope.launch {
        sessionManager.flushOverlayDraftNow()
        val error = sessionManager.errorMessage.value
        if (error == null) {
            Toast.makeText(service, "已保存", Toast.LENGTH_SHORT).show()
            hide()
        }
    }
}
```

This removes `saveForOverlaySource()` and `saveCompleted.first()` — the auto-save path already correctly handles both create and update cases.

- [ ] **Step 2: Add flush to `hide()` path** (close-triggered final save)

```kotlin
// CapsuleOverlayController.kt, in hide() before detach()
fun hide() {
    if (Looper.myLooper() != Looper.getMainLooper()) {
        mainHandler.post { hide() }
        return
    }
    if (composeView == null) return
    pendingDetach?.let { mainHandler.removeCallbacks(it) }
    // Flush any pending draft before closing
    scope.launch {
        sessionManager.flushOverlayDraftNow()
        detach()
    }
}
```

- [ ] **Step 3: Remove `saveForOverlaySource()` from FlashNoteSessionManager**

The entire `saveForOverlaySource()` method (lines 724-760) is now dead code. Remove the method and the related `_isSaving` / `_saveSucceeded` / `_saveCompleted` flows.

Also remove these imports if they become unused:
- `EmptyCapsuleContentException`
- `EmptyTodoItemsException`
- `NoteImageFileManager`
- `android.net.Uri`
- `java.io.File` (if unused after removal)

---

### Task 2: Embed full `TodoItem` fields in capsule JSON

**Files:**
- Modify: `core/src/main/java/com/minddump/core/data/local/TodoItemEntity.kt`
- Modify: `core/src/main/java/com/minddump/core/domain/TodoItem.kt`
- Modify: `app/src/main/java/com/minddump/app/web/MindDumpWebBridge.kt:647-679`
- Modify: `app/src/web/src/stores/capsuleStore.ts:17-22`

- [ ] **Step 1: Add `sortOrder` to `TodoItem` domain model** (for stable ordering in JSON)

The domain `TodoItem` already has `sortOrder`. Verify it's a public field:

```kotlin
// core/src/main/java/com/minddump/core/domain/TodoItem.kt — no change needed, already has sortOrder
```

- [ ] **Step 2: Update `capsuleToJson()` to serialize full TodoItem fields**

```kotlin
// MindDumpWebBridge.kt, inside capsuleToJson(), replace the todoItems JSONArray build (lines 661-667):

put("todoItems", JSONArray(todos.map { todo ->
    JSONObject().apply {
        put("id", todo.id)
        put("text", todo.content)
        put("completed", todo.isDone)
        put("order", todo.sortOrder)
        put("doneAt", todo.doneAt ?: JSONObject.NULL)
    }
}))
```

- [ ] **Step 3: Update TypeScript `TodoItemJson` interface**

```typescript
// app/src/web/src/stores/capsuleStore.ts
export interface TodoItemJson {
  id: number;
  text: string;
  completed: boolean;
  order: number;
  doneAt: number | null;
}
```

---

### Task 3: Refactor SPA Editor todo CRUD to direct JSBridge calls

**Files:**
- Modify: `app/src/web/src/routes/Editor.svelte`
- Modify: `app/src/web/src/stores/editorStore.ts`
- Modify: `app/src/web/src/components/TodoSection.svelte`

- [ ] **Step 1: Simplify `editorStore.ts` — remove `todoItems` store**

Remove the `todoItems` writable store. After capsule load, todo items are read-only from `capsule.todoItems`. All mutations go through JSBridge directly.

```typescript
// editorStore.ts
export const capsule = writable<CapsuleItem | null>(null);
export const markdown = writable("");
export const mediaItems = writable<MediaItemJson[]>([]);
export const capsuleType = writable<string>("BLUE");
export const loading = writable(false);

let saveTimer: ReturnType<typeof setTimeout> | null = null;

export async function loadCapsule(id: string) {
  loading.set(true);
  try {
    const c = await Native.getCapsule(id) as CapsuleItem | null;
    if (c) {
      capsule.set(c);
      markdown.set(c.content || "");
      mediaItems.set(c.mediaItems || []);
      capsuleType.set(c.capsuleType);
    } else {
      capsule.set(null);
      markdown.set("");
      mediaItems.set([]);
      capsuleType.set("BLUE");
    }
  } finally {
    loading.set(false);
  }
}

// scheduleSave etc remain for markdown/media/capsuleType only
const serialized = writable("");

export function scheduleSave() {
  if (saveTimer) clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    const c = getCapsuleSnapshot();
    if (!c) return;
    const prev = get(serialized);
    const next = JSON.stringify(c);
    if (prev === next) return;
    serialized.set(next);
    await Native.saveCapsule(c);
  }, 2000);
}

function getCapsuleSnapshot() {
  const c = get(capsule);
  if (!c) return null;
  return {
    ...c,
    content: get(markdown),
    capsuleType: get(capsuleType),
    mediaItems: get(mediaItems),
    // todoItems NOT included — NOT saved via saveCapsule snapshot
    // They are managed individually via Native.addTodoItem etc.
    updatedAt: Date.now(),
  };
}

export async function flushPendingSave() { /* unchanged */ }

markdown.subscribe(() => scheduleSave());
capsuleType.subscribe(() => scheduleSave());
mediaItems.subscribe(() => scheduleSave());
```

- [ ] **Step 2: Update JSBridge methods to return full capsule with todos**

The native bridge methods currently return minimal data. Change them to return the full capsule JSON (including embedded todoItems) so the SPA can update its store in one round-trip:

```kotlin
// MindDumpWebBridge.kt — change addTodoItem, toggleTodoItem, etc. to return capsule JSON

@JavascriptInterface
fun addTodoItem(capsuleId: String, text: String): String {
    return try {
        val result = runBlocking {
            val capsule = capsuleRepository.getById(capsuleId) ?: return@runBlocking "null"
            val existingTodos = capsuleRepository.listTodoItemsSync(capsuleId)
            val lines = existingTodos.map {
                TodoLineDraft(it.content, it.isDone)
            } + TodoLineDraft(text, false)
            capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
            // Return full capsule JSON
            capsuleToJson(capsuleRepository.getById(capsuleId)!!)
        }
        result
    } catch (e: Exception) {
        Log.e(TAG, "addTodoItem failed", e)
        "null"
    }
}

@JavascriptInterface
fun toggleTodoItem(capsuleId: String, index: Int): String {
    return try {
        runBlocking {
            val todos = capsuleRepository.listTodoItemsSync(capsuleId)
            if (index in todos.indices) {
                capsuleRepository.toggleTodoItemDone(todos[index].id, !todos[index].isDone)
            }
            capsuleToJson(capsuleRepository.getById(capsuleId)!!)
        }
    } catch (e: Exception) {
        Log.e(TAG, "toggleTodoItem failed", e)
        "null"
    }
}

@JavascriptInterface
fun deleteTodoItem(capsuleId: String, index: Int): String {
    return try {
        runBlocking {
            val todos = capsuleRepository.listTodoItemsSync(capsuleId)
            if (index in todos.indices) {
                val lines = todos.filterIndexed { i, _ -> i != index }
                    .map { TodoLineDraft(it.content, it.isDone) }
                capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
            }
            capsuleToJson(capsuleRepository.getById(capsuleId)!!)
        }
    } catch (e: Exception) {
        Log.e(TAG, "deleteTodoItem failed", e)
        "null"
    }
}

@JavascriptInterface
fun reorderTodoItems(capsuleId: String, fromIndex: Int, toIndex: Int): String {
    return try {
        runBlocking {
            val todos = capsuleRepository.listTodoItemsSync(capsuleId)
            if (fromIndex in todos.indices && toIndex in todos.indices) {
                val mutable = todos.toMutableList()
                val item = mutable.removeAt(fromIndex)
                mutable.add(toIndex, item)
                val lines = mutable.map { TodoLineDraft(it.content, it.isDone) }
                capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
            }
            capsuleToJson(capsuleRepository.getById(capsuleId)!!)
        }
    } catch (e: Exception) {
        Log.e(TAG, "reorderTodoItems failed", e)
        "null"
    }
}
```

Update `native.ts` to reflect the new return type:

```typescript
// native.ts — change return type from void/any to capsule object
addTodoItem(capsuleId: string, text: string): any {
  return call<any>("addTodoItem", capsuleId, text);
},
toggleTodoItem(capsuleId: string, index: number): any {
  return call<any>("toggleTodoItem", capsuleId, index);
},
deleteTodoItem(capsuleId: string, index: number): any {
  return call<any>("deleteTodoItem", capsuleId, index);
},
reorderTodoItems(capsuleId: string, fromIndex: number, toIndex: number): any {
  return call<any>("reorderTodoItems", capsuleId, fromIndex, toIndex);
},
```

- [ ] **Step 3: Rewrite `Editor.svelte` todo handlers — one round-trip per action**

Each handler calls the bridge method and updates the `capsule` store directly from the return value:

```typescript
// Editor.svelte
function handleAddTodo() {
  const updatedCapsule = Native.addTodoItem(capsuleId, "");
  if (updatedCapsule) capsule.set(updatedCapsule);
}

function handleToggleTodo(e: CustomEvent<number>) {
  const idx = e.detail;
  const updatedCapsule = Native.toggleTodoItem(capsuleId, idx);
  if (updatedCapsule) capsule.set(updatedCapsule);
}

function handleRemoveTodo(e: CustomEvent<number>) {
  const idx = e.detail;
  const updatedCapsule = Native.deleteTodoItem(capsuleId, idx);
  if (updatedCapsule) capsule.set(updatedCapsule);
}

function handleReorderTodo(e: CustomEvent<{ from: number; to: number }>) {
  const { from, to } = e.detail;
  const updatedCapsule = Native.reorderTodoItems(capsuleId, from, to);
  if (updatedCapsule) capsule.set(updatedCapsule);
}
```

- [ ] **Step 4: Add text-change loss-of-focus handling**

Text changes in TodoSection — update locally first for snappy UI, then sync on blur OR after 500ms debounce:

```typescript
// Editor.svelte — text change handler
let todoTextTimers: Map<number, ReturnType<typeof setTimeout>> = new Map();

function handleTodoTextChange(e: CustomEvent<{ idx: number; text: string }>) {
  const { idx, text } = e.detail;
  // Optimistic UI: update capsule store todoItems directly for instant feedback
  capsule.update(c => {
    if (!c) return c;
    const items = [...c.todoItems];
    if (items[idx]) items[idx] = { ...items[idx], text };
    return { ...c, todoItems: items };
  });
  
  // Sync via native on blur (handled in TodoSection), not here
}

// Called from TodoSection on blur
async function handleTodoBlur(e: CustomEvent<{ idx: number; text: string }>) {
  const { idx, text } = e.detail;
  // Force sync to native (debounce is irrelevant if blur covers it)
  Native.updateTodoItem(capsuleId, idx, text);
  loadCapsule(capsuleId);
}
```

- [ ] **Step 5: Update TodoSection to dispatch blur events**

Add an `on:blur` prop and `on:todoBlur` event:

```svelte
<!-- TodoSection.svelte — add onBlur to text input -->
<input 
  type="text" 
  value={item.text} 
  on:input={(e) => textChange(idx, e)} 
  on:blur={(e) => dispatch("blur", { idx, text: (e.target as HTMLInputElement).value })}
  ...
/>
```

And in `Editor.svelte`, wire the blur:

```svelte
<TodoSection
  items={$capsule?.todoItems || []}
  on:add={handleAddTodo}
  on:toggle={handleToggleTodo}
  on:remove={handleRemoveTodo}
  on:textChange={handleTodoTextChange}
  on:blur={handleTodoBlur}
  on:reorder={handleReorderTodo}
/>
```

- [ ] **Step 6: Remove `saveCapsule` call triggered by todoItems changes**

Since `todoItems` is removed from `editorStore`, the `scheduleSave` path no longer includes todo items. Ensure `getCapsuleSnapshot()` does not reference `todoItems` (already done in Step 1).

---

### Task 4: Home page todo preview (progress bar + 3 items)

**Files:**
- Modify: `app/src/web/src/components/CapsuleCard.svelte`

- [ ] **Step 1: Update `CapsuleCard.svelte` to render todo preview for ORANGE capsules**

```svelte
<script lang="ts">
  // ... existing imports and code ...

  // Sort: incomplete first, then completed
  const sortedTodoItems = capsule.todoItems
    ? [...capsule.todoItems].sort((a, b) => {
        if (a.completed !== b.completed) return a.completed ? 1 : -1;
        return a.order - b.order;
      })
    : [];
  
  const todoPreview = sortedTodoItems.slice(0, 3);
  const totalTodos = capsule.todoItems?.length || 0;
  const completedTodos = capsule.todoItems?.filter(t => t.completed).length || 0;
  const todoProgress = totalTodos > 0 ? (completedTodos / totalTodos) * 100 : 0;
  const remainingTodos = sortedTodoItems.length > 3 ? sortedTodoItems.length - 3 : 0;
</script>
```

Add the preview UI after the content paragraph and before the footer, only for TODO capsules:

```svelte
<!-- CapsuleCard.svelte — add after <p class="text-sm..."> -->
{#if capsule.todoItems?.length}
  <div class="mt-2 space-y-1">
    <!-- Progress bar -->
    <div class="flex items-center gap-2">
      <div class="flex-1 h-1.5 rounded-full bg-muted overflow-hidden">
        <div class="h-full bg-[var(--md-orange)] rounded-full transition-all" style="width: {todoProgress}%"></div>
      </div>
      <span class="text-[10px] text-muted-foreground font-medium">{completedTodos}/{totalTodos}</span>
    </div>
    <!-- First 3 items preview -->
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
```

---

### Task 5: Cleanup — remove dead JSBridge methods and types

**Files:**
- Modify: `app/src/main/java/com/minddump/app/web/MindDumpWebBridge.kt`

- [ ] **Step 1: Remove dead `updateTodoItem` bridge method (text sync via old index approach)**

Since text changes now sync via `onBlur` (not per-keystroke), and the return type of all bridge methods changed to full capsule, the old `updateTodoItem` bridge method is obsolete. Remove it from both Kotlin and TypeScript:

```kotlin
// MindDumpWebBridge.kt — DELETE the entire updateTodoItem method (lines 265-283)
```

```typescript
// native.ts — DELETE:
// updateTodoItem(capsuleId: string, index: number, text: string): void {
//   call<void>("updateTodoItem", capsuleId, index, text);
// },
```

Todo text changes are synced via the `handleTodoBlur` flow: blur triggers `Native.updateTodoItem()` → which will be added as a new bridge method.

- [ ] **Step 2: Add a new `updateTodoItem` bridge method (returning full capsule)**

This replaces the deleted one with better return value:

```kotlin
// MindDumpWebBridge.kt — add new updateTodoItem that returns full capsule
@JavascriptInterface
fun updateTodoItem(capsuleId: String, index: Int, text: String): String {
    return try {
        runBlocking {
            val todos = capsuleRepository.listTodoItemsSync(capsuleId)
            if (index in todos.indices) {
                val updated = todos.toMutableList().also {
                    it[index] = it[index].copy(content = text)
                }
                val lines = updated.map { TodoLineDraft(it.content, it.isDone) }
                capsuleRepository.replaceTodoItems(capsuleId, lines, CapsuleTypeValues.ORANGE)
            }
            capsuleToJson(capsuleRepository.getById(capsuleId)!!)
        }
    } catch (e: Exception) {
        Log.e(TAG, "updateTodoItem failed", e)
        "null"
    }
}
```

```typescript
// native.ts — add:
updateTodoItem(capsuleId: string, index: number, text: string): any {
  return call<any>("updateTodoItem", capsuleId, index, text);
},
```

- [ ] **Step 3: Remove dead `WebViewEditorDelegateProvider` todo stubs**

```kotlin
// MindDumpWebBridge.kt — in WebViewEditorDelegateProvider, remove:

// override val rows: List<TodoRow> get() = emptyList()
// override fun onTextChange(index: Int, text: String) { ... }
// override fun onToggle(index: Int) { ... }
// override fun onRemove(index: Int) { ... }
// override fun onAdd() { ... }

// Also remove the TodoDelegate import if no longer used
```

The `WebViewEditorDelegateProvider` can remain with `CapsuleTypeDelegate`, `MediaDelegate`, and `VoiceDelegate` only. The `TodoDelegate` interface should be checked — if it's no longer implemented anywhere, remove the interface file `core/src/main/java/com/minddump/core/editor/TodoDelegate.kt`.

> **Note:** `FlashNoteSessionManager.init` still uses `capsuleRepository.listTodoItemsSync()` for loading existing TODO capsules in overlay. The repository list methods must be kept.

---

### Task 6: Remove `saveForOverlaySource` token artifacts

**Files:**
- Modify: `service/src/main/java/com/minddump/service/flashnote/FlashNoteSessionManager.kt`

- [ ] **Step 1: Remove `_isSaving` state flow entirely**

Since `saveForOverlaySource()` was the only consumer of `_isSaving`, remove:
```kotlin
private val _isSaving = MutableStateFlow(false)
val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
```
And remove the `isSaving` collector in `CapsuleOverlayController.kt` line 137.

- [ ] **Step 2: Remove `_saveSucceeded` and `_saveCompleted` flows**

These were only consumed by the old `saveCompleted.first()` in `performSave()`. Remove:
```kotlin
private val _saveSucceeded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
val saveSucceeded: SharedFlow<Unit> = _saveSucceeded.asSharedFlow()
private val _saveCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
val saveCompleted: SharedFlow<Unit> = _saveCompleted.asSharedFlow()
```

- [ ] **Step 3: Clean up `isSaving` from Composable**

In `CapsuleOverlayController.kt` `attach()` method, remove:
```kotlin
val isSaving by sessionManager.isSaving.collectAsState()
```
And remove the `isSaving` parameter from `FlashNoteOverlayContent()`.

In `FlashNoteOverlayContent.kt`, remove the `isSaving` parameter from the function signature.

- [ ] **Step 4: Remove imports that are now unused**

Run `./gradlew :service:assembleDebug` and verify no compile errors. Remove any unused imports reported.

---

### Task 7: Backfill — QuickInputBar todo support (optional cleanup)

**Files:**
- Modify: `app/src/web/src/components/QuickInputBar.svelte`

Currently QuickInputBar always sends `todoItems: []` even for ORANGE type. Since we're removing todoItems from the `saveCapsule` path for todo capsules (Task 3), this is no longer a bug — saving an ORANGE capsule via QuickInputBar creates a NOTE capsule correctly via `capsuleRepository.insertNew()`.

**No change needed** for this task.
