<script lang="ts">
  import { onMount, onDestroy } from "svelte";
  import { Native, type MediaItemJson } from "../bridge/native";
  import SiyuanEditor from "../components/SiyuanEditor.svelte";
  import { navigate } from "../stores/routeStore";

  /**
   * 单组件调试页（Debug 构建从设置页进入）。
   * 只测 SiyuanEditor：编辑/媒体/事件；不承载真实业务保存语义。
   */
  type HostMode = "existing" | "lazy";

  let mode: HostMode = "existing";
  let hostId: string | null = null;
  let draftId: string | null = null;
  let draftCreatedForAttach = false;
  let editorRef: SiyuanEditor;
  let mediaEnabled = true;
  let voiceEnabled = true;
  let capsuleType = "BLUE";
  let mediaItems: MediaItemJson[] = [];
  let markdownPreview = "";
  let log: string[] = [];
  let creating = false;
  let componentKey = 0;

  function addLog(type: string, detail: unknown) {
    const text = typeof detail === "string" ? detail : JSON.stringify(detail);
    log = [`${new Date().toLocaleTimeString()} [${type}] ${text}`, ...log].slice(0, 30);
  }

  async function createHost() {
    if (creating) return;
    creating = true;
    const previous = hostId;
    try {
      const res = await Native.saveCapsule({
        content: "组件调试宿主",
        capsuleType: "BLUE",
        source: "debug",
        inputMethod: "manual",
      } as any);
      hostId = (res as any)?.id ?? null;
      // 重建宿主时回收上一份，避免 Home 里堆调试胶囊
      if (previous && previous !== hostId) {
        await Native.permanentlyDeleteCapsule(previous).catch((err: any) =>
          addLog("error", String(err?.message || err)),
        );
      }
      addLog("host", { hostId });
    } catch (e: any) {
      addLog("error", String(e?.message || e));
    } finally {
      creating = false;
    }
  }

  async function deleteHost() {
    const id = mode === "existing" ? hostId : draftId;
    if (!id) return;
    try {
      await Native.permanentlyDeleteCapsule(id);
      if (mode === "existing") hostId = null;
      else draftId = null;
      draftCreatedForAttach = false;
      mediaItems = [];
      addLog("host", `deleted ${id}`);
    } catch (e: any) {
      addLog("error", String(e?.message || e));
    }
  }

  function switchMode(next: HostMode) {
    mode = next;
    editorRef?.resetMediaSession();
    draftId = null;
    draftCreatedForAttach = false;
    mediaItems = [];
    if (next === "existing" && !hostId) void createHost();
    addLog("mode", next);
  }

  /** 惰性草稿模式：首次选图时由组件回调创建宿主胶囊。 */
  async function ensureDraft(): Promise<string | null> {
    if (draftId) return draftId;
    try {
      const res = await Native.saveCapsule({
        content: "组件调试草稿",
        capsuleType: "BLUE",
        source: "debug",
        inputMethod: "manual",
      } as any);
      draftId = (res as any)?.id ?? null;
      draftCreatedForAttach = !!draftId;
      addLog("draft", { draftId });
      return draftId;
    } catch (e: any) {
      addLog("error", String(e?.message || e));
      return null;
    }
  }

  function handleChange(e: CustomEvent<{ markdown: string }>) {
    addLog("change", `len=${e.detail.markdown.length}`);
  }

  function handleMediaChange(e: CustomEvent<{ items: MediaItemJson[]; added: MediaItemJson[] }>) {
    mediaItems = e.detail.items || [];
    draftCreatedForAttach = false;
    addLog("mediaChange", {
      items: mediaItems.length,
      added: (e.detail.added || []).length,
    });
  }

  function handleMediaCancelled(e: CustomEvent<{ capsuleId: string | null }>) {
    addLog("mediaCancelled", e.detail);
    const target = e.detail?.capsuleId;
    if (mode === "lazy" && target && draftCreatedForAttach && target === draftId) {
      draftId = null;
      void Native.permanentlyDeleteCapsule(target).catch((err: any) =>
        addLog("error", String(err?.message || err)),
      );
    }
    draftCreatedForAttach = false;
  }

  function handleMediaError(e: CustomEvent<{ capsuleId: string | null; error: string }>) {
    addLog("mediaError", e.detail);
  }

  function handleTypeChange(e: CustomEvent<{ capsuleType: string }>) {
    addLog("typeChange", e.detail.capsuleType);
  }

  function handleVoiceHint() {
    addLog("voiceHint", "tap");
  }

  function setSample() {
    const md = "# 组件调试\n\n- [ ] 待办 A\n- [x] 待办 B\n\n**加粗** 与 *斜体*";
    editorRef?.setMarkdown(md);
    addLog("setMarkdown", `len=${md.length}`);
  }

  function appendSample() {
    const md = `\n\n追加文本 ${new Date().toLocaleTimeString()}`;
    editorRef?.insertMarkdown(md);
    addLog("insertMarkdown", `len=${md.length}`);
  }

  function readMarkdown() {
    const md = editorRef?.getMarkdown() || "";
    markdownPreview = md;
    addLog("getMarkdown", `len=${md.length}`);
  }

  function flushEditor() {
    editorRef?.flush();
    addLog("flush", "ok");
  }

  function focusEditor() {
    editorRef?.focus();
    addLog("focus", "ok");
  }

  function resetMediaSession() {
    editorRef?.resetMediaSession();
    addLog("resetMediaSession", "ok");
  }

  function pick(source: "gallery" | "camera") {
    addLog("pickMedia", source);
    void editorRef?.pickMedia(source);
  }

  function rebuildComponent() {
    componentKey += 1;
    addLog("component", "rebuilt");
  }

  function goBack() {
    navigate("#/settings");
  }

  onMount(() => {
    void createHost();
  });

  onDestroy(() => {
    // 调试宿主不留给 Home：离开组件调试页（WebView 销毁）时清理
    if (hostId) void Native.permanentlyDeleteCapsule(hostId).catch(() => {});
    if (draftId) void Native.permanentlyDeleteCapsule(draftId).catch(() => {});
  });
</script>

<div class="debug-page" data-testid="debug-editor-page">
  <header class="top-bar">
    <button class="back-btn" on:click={goBack} aria-label="返回">←</button>
    <h1 class="title">Vditor 组件调试</h1>
    <span class="mode-badge">{mode === "existing" ? "已有宿主" : "惰性草稿"}</span>
  </header>

  <div class="body">
    <section class="panel">
      <div class="row">
        <span class="label">宿主模式</span>
        <span class="seg">
          <button class:on={mode === "existing"} on:click={() => switchMode("existing")}>已有宿主</button>
          <button class:on={mode === "lazy"} on:click={() => switchMode("lazy")}>惰性草稿</button>
        </span>
      </div>
      <div class="row">
        <span class="label">宿主 id</span>
        <code class="mono">{mode === "existing" ? hostId || "—" : draftId || "（首次选图创建）"}</code>
      </div>
      <div class="row wrap">
        <button on:click={() => void createHost()} disabled={creating}>重建宿主</button>
        <button on:click={() => void deleteHost()}>删除宿主</button>
        <button on:click={() => pick("gallery")}>相册</button>
        <button on:click={() => pick("camera")}>拍照</button>
        <button on:click={setSample}>设置示例</button>
        <button on:click={appendSample}>追加文本</button>
        <button on:click={readMarkdown}>读取 Markdown</button>
        <button on:click={flushEditor}>flush</button>
        <button on:click={focusEditor}>focus</button>
        <button on:click={resetMediaSession}>重置选图</button>
        <button on:click={rebuildComponent}>重建组件</button>
      </div>
      <div class="row wrap">
        <label class="check">
          <input type="checkbox" bind:checked={mediaEnabled} on:change={rebuildComponent} />
          媒体按钮
        </label>
        <label class="check">
          <input type="checkbox" bind:checked={voiceEnabled} on:change={rebuildComponent} />
          语音按钮
        </label>
        <span class="mono">media={mediaItems.length}</span>
        <span class="mono">markdown={markdownPreview.length}</span>
        <span class="mono">type={capsuleType}</span>
      </div>
    </section>

    <section class="editor-panel">
      {#key componentKey}
        <SiyuanEditor
          bind:this={editorRef}
          bind:capsuleType
          capsuleId={mode === "existing" ? hostId : null}
          ensureCapsuleId={mode === "lazy" ? ensureDraft : null}
          initialMarkdown=""
          placeholder="组件调试：类别、输入、加粗、待办、相册/拍照…"
          mediaEnabled={mediaEnabled}
          voiceEnabled={voiceEnabled}
          on:change={handleChange}
          on:typeChange={handleTypeChange}
          on:mediaChange={handleMediaChange}
          on:mediaCancelled={handleMediaCancelled}
          on:mediaError={handleMediaError}
          on:voiceHint={handleVoiceHint}
        />
      {/key}
    </section>

    <section class="panel">
      <div class="row">
        <span class="label">事件日志（最近 30 条）</span>
        <span class="mono">host={mode === "existing" ? hostId || "—" : draftId || "—"}</span>
      </div>
      <pre class="log">{log.length ? log.join("\n") : "（等待操作…）"}</pre>
    </section>

    {#if markdownPreview}
      <section class="panel">
        <div class="row"><span class="label">getMarkdown()</span></div>
        <pre class="preview">{markdownPreview}</pre>
      </section>
    {/if}
  </div>
</div>

<style>
  .debug-page {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
    color: var(--md-fg);
    overflow: hidden;
  }
  .top-bar {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 12px 16px;
    padding-top: max(12px, env(safe-area-inset-top));
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
  }
  .back-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 20px;
    min-width: 44px;
    min-height: 44px;
    cursor: pointer;
  }
  .title { flex: 1; font-size: 18px; font-weight: 600; }
  .mode-badge {
    font-size: 11px;
    padding: 4px 8px;
    border-radius: 999px;
    border: 1px solid var(--md-divider-strong);
    color: var(--md-fg2);
  }
  .body {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    padding: 8px 16px 24px;
    display: flex;
    flex-direction: column;
    gap: 12px;
    max-width: 720px;
    width: 100%;
    margin: 0 auto;
  }
  .panel {
    background: var(--md-paper);
    border: 1px solid var(--md-divider);
    border-radius: var(--md-r-paper-card);
    padding: 10px 12px;
  }
  .editor-panel {
    background: var(--md-surface);
    border: 1px solid var(--md-divider);
    border-radius: var(--md-r-paper-card);
    min-height: 320px;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
  .row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 6px 0;
    font-size: 13px;
  }
  .row.wrap { flex-wrap: wrap; justify-content: flex-start; }
  .label { color: var(--md-fg2); }
  .mono {
    font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    font-size: 11px;
    color: var(--md-fg3);
    word-break: break-all;
  }
  .seg {
    display: inline-flex;
    border: 1px solid var(--md-divider-strong);
    border-radius: 999px;
    overflow: hidden;
  }
  .seg button {
    border: none;
    background: none;
    color: var(--md-fg2);
    font-size: 12px;
    padding: 7px 12px;
    min-height: 36px;
    cursor: pointer;
  }
  .seg button.on { background: var(--md-accent); color: #fff; }
  .row button {
    min-height: 36px;
    padding: 6px 12px;
    border: 1px solid var(--md-divider-strong);
    border-radius: 999px;
    background: var(--md-surface);
    color: var(--md-fg);
    font-size: 12px;
    cursor: pointer;
  }
  .row button:disabled { opacity: 0.5; }
  .check {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    min-height: 36px;
    color: var(--md-fg);
  }
  .log,
  .preview {
    margin: 6px 0 0;
    max-height: 220px;
    overflow: auto;
    padding: 8px;
    border-radius: 8px;
    background: var(--md-canvas);
    color: var(--md-fg2);
    font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    font-size: 11px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-all;
  }
</style>
