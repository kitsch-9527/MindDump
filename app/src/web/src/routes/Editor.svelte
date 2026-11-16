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
  import { toast } from "../lib/toast";
  import { Native } from "../bridge/native";
  import EditorToolbar from "../components/EditorToolbar.svelte";
  import SiyuanEditor from "../components/SiyuanEditor.svelte";
  import TodoSection from "../components/TodoSection.svelte";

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
  // 相册/拍照/入库/内联插入统一由 SiyuanEditor 组件承担；本页只同步附件轨。
  function handleMediaChange(e: CustomEvent<{ items: any[] }>) {
    // 附件轨同步：避免后续 saveCapsule 用旧快照 replaceMediaItems 把新图删掉
    mediaItems.set(e.detail.items);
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

  function handleVoiceHint() {
    toast("语音追加入口随语音会话重构（M03）提供");
  }

  // 删除到回收站（10 号 §2：软删可恢复；二次确认避免误删）
  let deleteConfirm = false;
  let deleting = false;

  async function confirmDelete() {
    if (!lastLoadedId || deleting) return;
    deleting = true;
    try {
      await Native.deleteCapsule(lastLoadedId);
      deleteConfirm = false;
      lastLoadedId = null;
      toast("已移入回收站");
      location.hash = "#/home";
    } catch (e: any) {
      toast("删除失败：" + String(e?.message || e));
    } finally {
      deleting = false;
    }
  }

  function handleTypeChange(e: CustomEvent<{ capsuleType: string }>) {
    capsuleType.set(e.detail.capsuleType);
  }

  onDestroy(() => {
    siyuanRef?.flush();
    flushSaveNow();
  });
</script>

<div class="editor">
  <EditorToolbar
    on:back={goBack}
    on:gallery={() => void siyuanRef?.pickMedia("gallery")}
    on:camera={() => void siyuanRef?.pickMedia("camera")}
    on:done={goBack}
    on:delete={() => (deleteConfirm = true)}
  />

  {#if deleteConfirm}
    <div class="confirm-mask" role="dialog" aria-modal="true" aria-label="删除确认">
      <div class="confirm-card">
        <h4>删除这条胶囊？</h4>
        <p>将移入回收站，30 天内可恢复。</p>
        <div class="confirm-actions">
          <button class="action-btn" on:click={() => (deleteConfirm = false)}>取消</button>
          <button class="action-btn danger solid" disabled={deleting} on:click={confirmDelete}>
            {deleting ? "删除中…" : "删除"}
          </button>
        </div>
      </div>
    </div>
  {/if}

  {#if $loading}
    <div class="loading">加载中…</div>
  {:else if !$capsule}
    <div class="loading">胶囊不存在或已删除。</div>
  {:else}
    <div class="editor-body">
      {#if $saveError}
        <div class="save-error" role="alert">保存失败：{$saveError}</div>
      {:else if $saving}
        <div class="save-hint">保存中…</div>
      {/if}
      <SiyuanEditor
        bind:this={siyuanRef}
        capsuleId={lastLoadedId}
        capsuleType={$capsuleType}
        initialMarkdown={$markdown}
        placeholder="开始写…"
        on:change={handleMarkdownChange}
        on:typeChange={handleTypeChange}
        on:mediaChange={handleMediaChange}
        on:voiceHint={handleVoiceHint}
      />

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
    color: var(--md-error);
    background: rgba(229, 72, 77, 0.08);
  }
  .confirm-mask {
    position: fixed;
    inset: 0;
    background: rgba(0, 0, 0, 0.32);
    display: flex;
    align-items: flex-end;
    z-index: 40;
  }
  .confirm-card {
    width: 100%;
    background: var(--md-surface);
    border-radius: var(--md-r-sheet) var(--md-r-sheet) 0 0;
    padding: 20px 20px max(20px, env(safe-area-inset-bottom));
  }
  .confirm-card h4 { font: var(--md-t-titleL); color: var(--md-fg); margin-bottom: 6px; }
  .confirm-card p { color: var(--md-fg2); font-size: 13px; margin-bottom: 16px; }
  .confirm-actions { display: flex; gap: 10px; }
  .action-btn {
    flex: 1;
    min-height: var(--md-touch-min);
    border-radius: var(--md-r-pill);
    border: 1px solid var(--md-divider-strong);
    background: var(--md-surface);
    color: var(--md-fg);
    font-size: 15px;
  }
  .action-btn.danger { color: var(--md-error); border-color: var(--md-error); }
  .action-btn.danger.solid { background: var(--md-error); color: #fff; }
</style>
