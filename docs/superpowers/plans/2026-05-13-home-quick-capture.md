# 主页快速捕获 — 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将主页 FAB "+" 的行为从页面跳转改为底部弹出式快速捕获卡片

**Architecture:** 新增 QuickCaptureSheet.svelte 组件，嵌入 Home.svelte 中。卡片使用 `position: fixed; bottom: 0` 锚定在键盘上方，展开/收起通过 Svelte 条件渲染 + CSS transition 实现。提交后调用 Native.saveCapsule() 并刷新列表。

**Tech Stack:** Svelte 4 + Tailwind CSS + WebView (Android)

---

## 涉及文件

| 操作 | 文件 | 说明 |
|------|------|------|
| Create | `app/src/web/src/components/QuickCaptureSheet.svelte` | 底部快速捕获卡片组件 |
| Modify | `app/src/web/src/routes/Home.svelte` | 集成 QuickCaptureSheet，修改 FAB 行为 |
| Modify | `app/src/main/AndroidManifest.xml` | 添加 windowSoftInputMode="adjustResize" |

---

### Task 1: 创建 QuickCaptureSheet 组件

**Files:**
- Create: `app/src/web/src/components/QuickCaptureSheet.svelte`

- [ ] **Step 1: 创建组件骨架**

```svelte
<script lang="ts">
  import { createEventDispatcher, onMount } from "svelte";
  import { Native } from "../bridge/native";
  import CapsuleTypePicker from "./CapsuleTypePicker.svelte";

  const dispatch = createEventDispatcher();

  let capsuleType: string = "BLUE";
  let text: string = "";
  let attachments: { uri: string; mimeType: string }[] = [];
  let sending = false;
  let inputEl: HTMLTextAreaElement;

  export function focus() {
    inputEl?.focus();
  }

  function handleTypeChange(e: CustomEvent<string>) {
    capsuleType = e.detail;
  }

  function handleBold() {
    const el = inputEl;
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const selected = text.substring(start, end);
    const before = text.substring(0, start);
    const after = text.substring(end);
    if (selected) {
      text = `${before}**${selected}**${after}`;
      requestAnimationFrame(() => {
        el.focus();
        el.setSelectionRange(start + 2, start + 2 + selected.length);
      });
    } else {
      text = `${before}****${after}`;
      requestAnimationFrame(() => {
        el.focus();
        el.setSelectionRange(start + 2, start + 2);
      });
    }
  }

  function handleList() {
    const el = inputEl;
    const pos = el.selectionStart;
    const before = text.substring(0, pos);
    const after = text.substring(el.selectionEnd);
    text = `${before}- ${after}`;
    requestAnimationFrame(() => {
      el.focus();
      el.setSelectionRange(pos + 2, pos + 2);
    });
  }

  async function pickFromGallery() {
    try {
      const result = await Native.pickMedia();
      if (result && result.length > 0) {
        attachments = [...attachments, ...result];
        dispatch("attachmentsChange", attachments);
      }
    } catch (e) {
      console.error("pickMedia failed", e);
    }
  }

  async function takePhoto() {
    try {
      const result = await Native.capturePhoto();
      if (result) {
        attachments = [...attachments, result];
        dispatch("attachmentsChange", attachments);
      }
    } catch (e) {
      console.error("capturePhoto failed", e);
    }
  }

  function removeAttachment(index: number) {
    attachments = attachments.filter((_, i) => i !== index);
    dispatch("attachmentsChange", attachments);
  }

  async function handleSend() {
    const content = text.trim();
    if (!content || sending) return;
    sending = true;
    try {
      const capsule = {
        id: "",
        content,
        capsuleType,
        tags: [],
        source: "home_list",
        attributionSource: null,
        todoItems: [],
        mediaItems: attachments.map((a) => ({
          uri: a.uri,
          mimeType: a.mimeType,
        })),
        createdAt: Date.now(),
        updatedAt: Date.now(),
      };
      await Native.saveCapsule(capsule);
      dispatch("submit");
    } catch (err) {
      console.error("Save failed", err);
    } finally {
      sending = false;
    }
  }

  function handleCancel() {
    dispatch("cancel");
  }

  function onTextareaInput() {
    // Auto-resize textarea
    if (inputEl) {
      inputEl.style.height = "auto";
      inputEl.style.height = inputEl.scrollHeight + "px";
    }
  }
</script>
```

- [ ] **Step 2: 添加组件模板和样式**

```svelte
<!-- svelte-ignore a11y-click-events-have-key-events -->
<!-- svelte-ignore a11y-no-static-element-interactions -->
<div
  class="quick-capture-overlay"
  on:click|self={handleCancel}
  transition:fade={{ duration: 150 }}
>
  <div
    class="quick-capture-sheet"
    class:sending
    in:slide={{ duration: 200, easing: (t) => 1 - Math.pow(1 - t, 3) }}
    out:slide={{ duration: 150 }}
  >
    <!-- Type Picker -->
    <div class="sheet-type-row">
      <CapsuleTypePicker compact selected={capsuleType} on:change={handleTypeChange} />
    </div>

    <!-- Text Input -->
    <div class="sheet-input-area">
      <textarea
        bind:this={inputEl}
        bind:value={text}
        on:input={onTextareaInput}
        class="sheet-textarea"
        placeholder="在这里输入..."
        rows={1}
      ></textarea>
    </div>

    <!-- Attachment Preview -->
    {#if attachments.length > 0}
      <div class="sheet-attachment-row">
        {#each attachments as att, i}
          <div class="sheet-attachment-thumb">
            <img src={att.uri} alt="attachment" />
            <button
              class="sheet-attachment-remove"
              on:click={() => removeAttachment(i)}
              aria-label="Remove"
            >×</button>
          </div>
        {/each}
      </div>
    {/if}

    <!-- Toolbar -->
    <div class="sheet-toolbar">
      <div class="sheet-tool-group">
        <button class="sheet-tool-btn" on:click={pickFromGallery} aria-label="相册" title="相册">
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2">
            <rect x="3" y="3" width="18" height="18" rx="2" ry="2"/>
            <circle cx="8.5" cy="8.5" r="1.5"/>
            <polyline points="21 15 16 10 5 21"/>
          </svg>
        </button>
        <button class="sheet-tool-btn" on:click={takePhoto} aria-label="拍照" title="拍照">
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/>
            <circle cx="12" cy="13" r="4"/>
          </svg>
        </button>
        <span class="sheet-tool-divider"></span>
        <button class="sheet-tool-btn" on:click={handleBold} aria-label="Bold" title="Bold">
          <strong>B</strong>
        </button>
        <button class="sheet-tool-btn" on:click={handleList} aria-label="列表" title="列表">
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2">
            <line x1="8" y1="6" x2="21" y2="6"/>
            <line x1="8" y1="12" x2="21" y2="12"/>
            <line x1="8" y1="18" x2="21" y2="18"/>
            <line x1="3" y1="6" x2="3.01" y2="6"/>
            <line x1="3" y1="12" x2="3.01" y2="12"/>
            <line x1="3" y1="18" x2="3.01" y2="18"/>
          </svg>
        </button>
      </div>
      <button
        class="sheet-send-btn"
        class:sheet-send-ready={text.trim().length > 0}
        disabled={!text.trim() || sending}
        on:click={handleSend}
        aria-label="Send"
      >
        {#if sending}
          <span class="sheet-sending-indicator"></span>
        {:else}
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2">
            <line x1="22" y1="2" x2="11" y2="13"/>
            <polygon points="22 2 15 22 11 13 2 9 22 2"/>
          </svg>
        {/if}
      </button>
    </div>
  </div>
</div>

<style>
  .quick-capture-overlay {
    position: fixed;
    inset: 0;
    z-index: 100;
    background: rgba(0, 0, 0, 0.3);
    display: flex;
    align-items: flex-end;
  }

  .quick-capture-sheet {
    width: 100%;
    background: var(--md-paper, #FDFBF7);
    border-radius: 16px 16px 0 0;
    box-shadow: 0 -4px 24px rgba(0, 0, 0, 0.15);
    display: flex;
    flex-direction: column;
    max-height: 40vh;
    overflow: hidden;
    padding-bottom: env(safe-area-inset-bottom, 0px);
  }

  .quick-capture-sheet.sending {
    opacity: 0.7;
    pointer-events: none;
  }

  .sheet-type-row {
    padding: 12px 16px 4px;
    flex-shrink: 0;
  }

  .sheet-input-area {
    flex: 1;
    overflow-y: auto;
    padding: 4px 16px;
    min-height: 0;
  }

  .sheet-textarea {
    width: 100%;
    border: none;
    background: none;
    font-size: 16px;
    line-height: 1.5;
    color: var(--md-primary, #4A3B33);
    resize: none;
    outline: none;
    font-family: inherit;
    padding: 4px 0;
    min-height: 24px;
    max-height: calc(40vh - 140px);
    box-sizing: border-box;
  }

  .sheet-textarea::placeholder {
    color: var(--md-notepad-hint, #90887E);
  }

  .sheet-attachment-row {
    display: flex;
    gap: 8px;
    padding: 8px 16px;
    overflow-x: auto;
    flex-shrink: 0;
  }

  .sheet-attachment-thumb {
    position: relative;
    width: 64px;
    height: 64px;
    border-radius: 8px;
    overflow: hidden;
    flex-shrink: 0;
    border: 1px solid var(--md-divider, #E4DDD2);
  }

  .sheet-attachment-thumb img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }

  .sheet-attachment-remove {
    position: absolute;
    top: -4px;
    right: -4px;
    width: 20px;
    height: 20px;
    border-radius: 50%;
    border: none;
    background: var(--md-error, #C06052);
    color: #fff;
    font-size: 14px;
    line-height: 1;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 0;
  }

  .sheet-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 8px 16px;
    padding-bottom: max(8px, env(safe-area-inset-bottom));
    border-top: 1px solid var(--md-divider, #E4DDD2);
    flex-shrink: 0;
  }

  .sheet-tool-group {
    display: flex;
    align-items: center;
    gap: 4px;
  }

  .sheet-tool-btn {
    width: 36px;
    height: 36px;
    border: none;
    background: transparent;
    border-radius: 8px;
    color: var(--md-primary, #4A3B33);
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 16px;
    padding: 0;
    transition: background 0.15s;
  }

  .sheet-tool-btn:active {
    background: var(--md-gutter, #EFE4D3);
  }

  .sheet-tool-divider {
    width: 1px;
    height: 24px;
    background: var(--md-divider, #E4DDD2);
    margin: 0 4px;
  }

  .sheet-send-btn {
    width: 40px;
    height: 40px;
    border-radius: 50%;
    border: none;
    background: var(--md-divider, #E4DDD2);
    color: var(--md-primary, #4A3B33);
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 0;
    transition: background 0.15s, opacity 0.15s;
    opacity: 0.5;
  }

  .sheet-send-btn.sheet-send-ready {
    background: var(--md-accent, #5D4D43);
    color: var(--md-top-bar-fg, #F2F0EC);
    opacity: 1;
  }

  .sheet-send-btn:disabled {
    cursor: default;
  }

  .sheet-sending-indicator {
    width: 16px;
    height: 16px;
    border: 2px solid var(--md-top-bar-fg, #F2F0EC);
    border-top-color: transparent;
    border-radius: 50%;
    animation: spin 0.6s linear infinite;
  }

  @keyframes spin {
    to { transform: rotate(360deg); }
  }
</style>
```

Note: This component uses Svelte transitions (`fade`, `slide`). The `slide` transition uses a cubic-bezier easing for a smooth bottom-up animation.

- [ ] **Step 3: 验证编译**

Run: `cd app/src/web && npx vite build 2>&1 | tail -20`
Expected: Build succeeds with no errors related to QuickCaptureSheet

---

### Task 2: 修改 Home.svelte

**Files:**
- Modify: `app/src/web/src/routes/Home.svelte`

- [ ] **Step 1: 导入 QuickCaptureSheet 并添加状态**

Add import at top of script section:
```svelte
<script lang="ts">
  import { onMount } from "svelte";
  import { loadDates, typeFilter } from "../stores/capsuleStore";
  import SearchBar from "../components/SearchBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import CapsuleList from "../components/CapsuleList.svelte";
  import QuickCaptureSheet from "../components/QuickCaptureSheet.svelte";  // ADD
  import { Native } from "../bridge/native";

  let showQuickCapture = false;
  let quickCaptureSheet: QuickCaptureSheet;

  function openCapture() {
    showQuickCapture = true;
  }

  function handleQuickCaptureSubmit() {
    showQuickCapture = false;
    loadDates();
  }

  function handleQuickCaptureCancel() {
    showQuickCapture = false;
  }

  // Remove the old openCapture that did hash navigation:
  // function openCapture() { location.hash = "#/capture?source=home"; }
</script>
```

- [ ] **Step 2: 更新模板**

In the template, keep the FAB button but change its click handler to toggle the sheet:

```svelte
<button class="fab" on:click={openCapture} aria-label="New capsule">+</button>

{#if showQuickCapture}
  <QuickCaptureSheet
    on:submit={handleQuickCaptureSubmit}
    on:cancel={handleQuickCaptureCancel}
  />
{/if}
```

The FAB click handler now calls `showQuickCapture = true` instead of `location.hash = "#/capture?source=home"`.

- [ ] **Step 3: 从 Home.svelte 删除不再需要的 hash 导航**

Remove the old `openCapture()` function that does `location.hash = "#/capture?source=home"`.

- [ ] **Step 4: 验证编译**

Run: `cd app/src/web && npx vite build 2>&1 | tail -20`
Expected: Build succeeds

---

### Task 3: 添加 adjustResize 到 AndroidManifest

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`

- [ ] **Step 1: 在 MainActivity 添加 windowSoftInputMode**

```xml
<activity
    android:name=".MainActivity"
    android:windowSoftInputMode="adjustResize"
    ...>
```

This ensures the WebView viewport resizes when the keyboard appears, so the fixed-position bottom sheet naturally sits above the keyboard.

- [ ] **Step 2: 验证编译**

Run: `cd /Users/kitsch/code/anzhuo/MindDump && ./gradlew :app:compileDebugKotlin 2>&1 | tail -10`
Expected: BUILD SUCCESSFUL

---

### Task 4: 构建并验证

- [ ] **Step 1: 构建完整 web bundle**

```bash
cd app/src/web && npx vite build
```

Check that `app/src/main/assets/web/bundle.js` is updated (file size changed).

- [ ] **Step 2: 构建 Android APK**

```bash
cd /Users/kitsch/code/anzhuo/MindDump && ./gradlew assembleDebug
```

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 提交变更**

```bash
jj commit -m "feat(home): 主页点击+号弹出底部快速捕获卡片"
```

---

## 验证清单

- [ ] FAB "+" 点击后: FAB 消失 → 底部卡片滑入 → 键盘弹出
- [ ] 胶囊类型选择器正常工作
- [ ] 文本输入自动扩展、最大高度限制
- [ ] 格式工具栏: B 按钮插入 `**`，列表按钮插入 `- `
- [ ] 附件预览区（相册/拍照）正常添加和删除
- [ ] 无附件时预览区隐藏
- [ ] 发送按钮在空内容时置灰
- [ ] 提交后卡片收起、列表刷新
- [ ] 点击遮罩层/返回收起卡片
- [ ] 重复提交防护
- [ ] 提交的胶囊 source = "home_list"
- [ ] 动画流畅（展开 ~200ms，收起 ~150ms）
- [ ] 键盘弹起/收起不破坏布局
