<script lang="ts">
  import { onDestroy, onMount } from "svelte";
  import { fade, fly } from "svelte/transition";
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
    lastSavedAt,
    flushSaveNow,
    flushTrackText,
    setEditorBridge,
    resetEditor,
    addTodo,
    toggleTodo,
    updateTodoText,
    removeTodo,
    reorderTodos,
  } from "../stores/editorStore";
  import { saveStatus } from "../lib/saveStatus";
  import { routeState } from "../stores/routeStore";
  import { toast } from "../lib/toast";
  import { Native } from "../bridge/native";
  import EditorToolbar from "../components/EditorToolbar.svelte";
  import SiyuanEditor from "../components/SiyuanEditor.svelte";
  import TodoSection from "../components/TodoSection.svelte";
  import VoiceWaveStrip from "../components/VoiceWaveStrip.svelte";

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

  // 相册/拍照/入库/内联插入统一由 SiyuanEditor 承担（更多面板直调 pickMedia）；本页只同步附件轨。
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

  // ── 保存状态行（08 号 T2.2）：三态派生，常驻 18px；失败可点 = flushSaveNow ──────
  $: status = saveStatus($saving, $saveError, $lastSavedAt);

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

  // 25 号 X7：store 处理「别处改了当前胶囊」时，先收这里的挂起输入、等它空闲再动正文
  onMount(() => {
    setEditorBridge({
      flush: () => siyuanRef?.flush(),
      isEditing: () => siyuanRef?.isEditing() ?? false,
    });
  });

  onDestroy(() => {
    siyuanRef?.flush();
    flushSaveNow();
    setEditorBridge(null);
  });
</script>

<div class="editor">
  <EditorToolbar
    on:back={goBack}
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
    <!-- 加载骨架（shimmer）：正文卡形状预览，避免加载闪跳 -->
    <div class="editor-scroll" aria-label="加载中">
      <div class="paper-card skeleton-card">
        <div class="sk-chips"></div>
        <div class="sk-bar"></div>
        <div class="sk-bar sk-bar--85"></div>
        <div class="sk-bar sk-bar--70"></div>
        <div class="sk-bar sk-bar--40"></div>
      </div>
    </div>
  {:else if !$capsule}
    <!-- 空态（胶囊不存在或已删除）+ 返回列表 pill -->
    <div class="editor-empty" in:fade={{ duration: 140 }}>
      <p>胶囊不存在或已删除。</p>
      <button class="back-pill" on:click={goBack}>返回列表</button>
    </div>
  {:else}
    <div
      class="editor-scroll"
      in:fly={{ y: 8, duration: 200 }}
    >
      <!-- 保存状态行：常驻 18px 防跳动；失败态可点重试（08 号 T2.2） -->
      {#if status.state === "error"}
        <button class="status-line error" role="alert" on:click={() => flushSaveNow()}>
          {status.text}
        </button>
      {:else}
        <div class="status-line" data-state={status.state}>{status.text}</div>
      {/if}
      <div class="paper-card">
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
      </div>

      <!-- 待办轨 = 正文的派生视图（25 号 X5）；只有 ORANGE 胶囊有待办（X9） -->
      {#if $capsuleType === "ORANGE"}
        <div class="todo-card">
          <TodoSection
            items={$todoItems}
            on:add={handleAddTodo}
            on:toggle={(e) => void toggleTodo(e.detail)}
            on:remove={(e) => void removeTodo(e.detail)}
            on:textChange={handleTodoTextChange}
            on:blur={() => flushTrackText()}
            on:reorder={(e) => void reorderTodos(e.detail.from, e.detail.to)}
          />
        </div>
      {/if}

      <!-- 录音波形条（波形条设计稿 §3.1）：编辑页滚动流最末；带录音才出现 -->
      {#if $capsule?.voiceRecordingPath && lastLoadedId}
        <VoiceWaveStrip
          capsuleId={lastLoadedId}
          voiceRecordingPath={$capsule.voiceRecordingPath}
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
  .editor-scroll { flex: 1; overflow-y: auto; }
  /* ≥600dp 视口限宽 640 居中（08 号 T2.4，平板/折叠展开） */
  @media (min-width: 600px) {
    .editor-scroll {
      max-width: 640px;
      margin: 0 auto;
      width: 100%;
    }
  }
  /* 白卡几何（08 号 T2.4）：radius 16 · margin 12 */
  .paper-card {
    background: var(--md-surface);
    border-radius: var(--md-r-card);
    margin: 0 12px 12px;
    min-height: 240px;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
  .todo-card {
    background: var(--md-surface);
    border-radius: var(--md-r-card);
    margin: 0 12px 12px;
    overflow: hidden;
  }
  .todo-card :global(.todo-section) { background: var(--md-surface); border-top: none; }

  /* ── 保存状态行：常驻 18px（08 号 T2.2）────────────────────────── */
  .status-line {
    height: 18px;
    line-height: 18px;
    margin: 4px 16px 0;
    font-size: 11px;
    color: var(--md-fg3);
    background: none;
    border: none;
    padding: 0;
    text-align: left;
  }
  .status-line.error {
    color: var(--md-error);
    cursor: pointer;
    text-decoration: underline;
  }

  /* ── 加载骨架（shimmer）────────────────────────────────────────── */
  .skeleton-card { padding: 16px; gap: 12px; }
  .sk-chips, .sk-bar {
    border-radius: 8px;
    background: linear-gradient(
      100deg,
      var(--md-divider) 30%,
      color-mix(in srgb, var(--md-fg) 6%, var(--md-divider)) 50%,
      var(--md-divider) 70%
    );
    background-size: 200% 100%;
    animation: sk-shimmer 1.2s linear infinite;
  }
  .sk-chips { width: 70%; height: 32px; }
  .sk-bar { width: 100%; height: 16px; }
  .sk-bar--85 { width: 85%; }
  .sk-bar--70 { width: 70%; }
  .sk-bar--40 { width: 40%; }
  @keyframes sk-shimmer {
    from { background-position: 200% 0; }
    to { background-position: -200% 0; }
  }
  @media (prefers-reduced-motion: reduce) {
    .sk-chips, .sk-bar { animation: none; }
  }

  /* ── 空态 ──────────────────────────────────────────────────────── */
  .editor-empty {
    flex: 1;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 16px;
    color: var(--md-secondary);
    font-size: 14px;
  }
  .back-pill {
    min-height: 44px;
    padding: 0 22px;
    border-radius: var(--md-r-pill);
    border: 1px solid var(--md-divider-strong);
    background: var(--md-surface);
    color: var(--md-fg);
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
  }
  .back-pill:active { background: var(--md-divider); }

  /* ── 删除确认 sheet（pill 语言对齐）───────────────────────────── */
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
