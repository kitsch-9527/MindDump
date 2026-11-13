<script lang="ts">
  import { onDestroy } from "svelte";
  import {
    loadCapsule,
    capsule,
    markdown,
    todoItems,
    mediaItems,
    capsuleType,
    loading,
    saving,
    saveError,
    flushSaveNow,
    resetEditor,
    addTodo,
    toggleTodo,
    updateTodoText,
    removeTodo,
    reorderTodos,
  } from "../stores/editorStore";
  import { routeState } from "../stores/routeStore";
  import { Native } from "../bridge/native";
  import EditorToolbar from "../components/EditorToolbar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import SiyuanEditor from "../components/SiyuanEditor.svelte";
  import TodoSection from "../components/TodoSection.svelte";
  import AttachmentTray from "../components/AttachmentTray.svelte";

  /** β1：保活挂载 —— 每次进入 #/editor/:id 时按当前路由参数重新加载。 */
  let lastLoadedId: string | null = null;

  // Vditor 实例引用：离开编辑器前从实例取最新值（flush-on-leave）
  let siyuanRef: SiyuanEditor;

  $: {
    const route = $routeState.route;
    if (route.startsWith("/editor/")) {
      const id = route.split("/editor/")[1];
      if (id && id !== lastLoadedId) {
        lastLoadedId = id;
        void loadCapsule(id);
      }
    } else if (lastLoadedId !== null) {
      // flush-on-leave（05 号）：离开编辑器立即保存
      flushSaveNow();
      lastLoadedId = null;
    }
  }

  // 页面隐藏（切回 Home）时 Svelte 不触发路由回调兜底 —— 路由回调已覆盖；此处处理导航离开
  function handleAttach() {
    if (!lastLoadedId) return;
    // α2/C-5 修复：pickMedia 走真 ActivityResult 桥，结果经 mediaPicked 事件回传
    Native.pickMedia().catch((e) => console.error("pickMedia failed", e));
  }

  let mediaPickedUnsub: (() => void) | null = null;
  if (typeof window !== "undefined") {
    mediaPickedUnsub = Native.on("mediaPicked", async (payload: any) => {
      if (!lastLoadedId || !payload?.uris?.length) return;
      try {
        await Native.attachMediaItems(
          lastLoadedId,
          payload.uris.map((uri: string) => ({ uri, mimeType: "image/*" })),
        );
        await loadCapsule(lastLoadedId);
      } catch (e) {
        console.error("attachMediaItems failed", e);
      }
    });
  }

  function goBack() {
    // flush-on-leave（05 号）：先从 Vditor 实例同步最新 markdown 到 store 再保存
    siyuanRef?.flush();
    flushSaveNow();
    location.hash = "#/home";
  }

  function handleAddTodo() {
    void addTodo("");
    // 新增行聚焦由 TodoSection 内部处理
  }

  function handleTodoTextChange(e: CustomEvent<{ idx: number; text: string }>) {
    const { idx, text } = e.detail;
    void updateTodoText(idx, text);
  }

  function handleMarkdownChange(e: CustomEvent<{ markdown: string }>) {
    markdown.set(e.detail.markdown);
  }

  function handleTypeChange(e: CustomEvent<string>) {
    capsuleType.set(e.detail);
  }

  onDestroy(() => {
    mediaPickedUnsub?.();
    siyuanRef?.flush();
    flushSaveNow();
  });
</script>

<div class="editor">
  <EditorToolbar
    capsuleType={$capsuleType}
    on:back={goBack}
    on:attach={handleAttach}
    on:done={goBack}
  />

  {#if $loading}
    <div class="loading">Loading...</div>
  {:else if !$capsule}
    <div class="loading">Capsule not found.</div>
  {:else}
    <div class="editor-body">
      {#if $saveError}
        <div class="save-error" role="alert">保存失败：{$saveError}</div>
      {:else if $saving}
        <div class="save-hint">保存中…</div>
      {/if}
      <CapsuleTypePicker compact selected={$capsuleType} on:change={handleTypeChange} />
      <SiyuanEditor
        bind:this={siyuanRef}
        initialMarkdown={$markdown}
        placeholder="Start writing..."
        on:change={handleMarkdownChange}
      />
      <AttachmentTray items={$mediaItems} on:remove={(e) => {}} on:add={handleAttach} />

      {#if $capsuleType === "ORANGE" || ($todoItems && $todoItems.length > 0)}
        <TodoSection
          items={$todoItems}
          on:add={handleAddTodo}
          on:toggle={(e) => void toggleTodo(e.detail)}
          on:remove={(e) => void removeTodo(e.detail)}
          on:textChange={handleTodoTextChange}
          on:reorder={(e) => void reorderTodos(e.detail.from, e.detail.to)}
        />
      {/if}
    </div>
  {/if}
</div>

<style>
  .editor {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
  }
  .editor-body { flex: 1; overflow-y: auto; }
  .loading { padding: 24px; text-align: center; color: var(--md-secondary); }
  .save-hint { padding: 4px 16px; font-size: 12px; color: var(--md-secondary); }
  .save-error {
    padding: 8px 16px;
    font-size: 13px;
    color: #b3261e;
    background: rgba(179, 38, 30, 0.08);
  }
</style>
