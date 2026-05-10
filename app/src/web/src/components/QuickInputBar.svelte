<script lang="ts">
  import { Native } from "../bridge/native";
  import RichMarkdownField from "./RichMarkdownField.svelte";
  import CapsuleTypePicker from "./CapsuleTypePicker.svelte";

  let { onsaved }: { onsaved?: () => void } = $props();

  let expanded = $state(false);
  let capsuleTypeValue = $state("FLASH");
  let sourceValue = $state("");
  let attachments: { uri: string; mimeType: string; fileName: string }[] = $state([]);
  let editor = $state<RichMarkdownField>();
  let composing = false;
  let dropActive = $state(false);
  let editorContainer = $state<HTMLDivElement>();

  function handleContentChange(_detail: { markdown: string }) {
    // content tracked on save
  }

  async function handlePaste(e: ClipboardEvent) {
    const items = e.clipboardData?.items;
    if (!items) return;
    const imageFiles: File[] = [];
    for (let i = 0; i < items.length; i++) {
      const item = items[i];
      if (item.kind === "file" && item.type.startsWith("image/")) {
        const file = item.getAsFile();
        if (file) imageFiles.push(file);
      }
    }
    if (imageFiles.length === 0) return;
    e.preventDefault();
    for (const file of imageFiles) {
      await uploadAttachmentFile(file);
    }
  }

  async function handleDrop(e: DragEvent) {
    e.preventDefault();
    dropActive = false;
    const files = Array.from(e.dataTransfer?.files || []);
    for (const file of files) {
      if (file.type.startsWith("image/")) {
        await uploadAttachmentFile(file);
      }
    }
  }

  function handleDragOver(e: DragEvent) {
    e.preventDefault();
    dropActive = true;
  }

  function handleDragLeave() {
    dropActive = false;
  }

  async function uploadAttachmentFile(file: File) {
    try {
      const buffer = await file.arrayBuffer();
      const bytes = new Uint8Array(buffer);
      let binary = "";
      for (let i = 0; i < bytes.length; i++) {
        binary += String.fromCharCode(bytes[i]);
      }
      const base64 = btoa(binary);
      const result = await Native.saveImageData(base64, file.name, file.type);
      if (result?.uri) {
        attachments = [...attachments, {
          uri: result.uri,
          mimeType: file.type,
          fileName: file.name,
        }];
      }
    } catch (e) {
      console.error("Upload attachment failed", e);
    }
  }

  function startCompose() {
    expanded = true;
    composing = true;
  }

  function cancelCompose() {
    reset();
  }

  function reset() {
    expanded = false;
    composing = false;
    sourceValue = "";
    attachments = [];
    if (editor) editor.setEditorMarkdown("");
  }

  async function handleSave() {
    const text = editor?.getEditorMarkdown()?.trim();
    if (!text && attachments.length === 0) return;
    try {
      const capsule = {
        id: "",
        content: text || "",
        capsuleType: capsuleTypeValue,
        tags: [],
        source: "home",
        attributionSource: sourceValue || null,
        todoItems: [],
        mediaItems: attachments,
        createdAt: Date.now(),
        updatedAt: Date.now(),
      };
      const result = await Native.saveCapsule(capsule);
      if (result && (result as any).error) {
        console.error("Quick capture save failed:", (result as any).error);
        return;
      }
      reset();
      onsaved?.();
    } catch (err) {
      console.error("Quick capture save failed", err);
    }
  }

  function handlePickMedia() {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/*';
    input.multiple = true;
    input.addEventListener('change', async () => {
      const files = Array.from(input.files || []);
      for (const file of files) {
        if (file.type.startsWith('image/')) {
          await uploadAttachmentFile(file);
        }
      }
    });
    input.click();
  }

  function removeAttachment(idx: number) {
    attachments = attachments.filter((_, i) => i !== idx);
  }

  function onToolAction(fn: keyof RichMarkdownField) {
    return () => (editor as any)?.[fn]?.();
  }
</script>

<div class="quick-input-bar">
  {#if !expanded}
    <button
      class="quick-input-trigger"
      onclick={startCompose}
      aria-label="快速记录"
    >
      <span class="trigger-icon">+</span>
      <span class="trigger-text">快速记录</span>
    </button>
  {:else}
    <div class="quick-input-card">
      <div class="quick-editor" class:drop-active={dropActive}
        role="region" aria-label="编辑器"
        bind:this={editorContainer}
        onpaste={handlePaste}
        ondragover={handleDragOver}
        ondragleave={handleDragLeave}
        ondrop={handleDrop}
      >
        <RichMarkdownField
          bind:this={editor}
          initialMarkdown=""
          placeholder="你在想什么？"
          onchange={handleContentChange}
        />
      </div>

      <!-- Toolbar -->
      <div class="quick-toolbar">
        <div class="tool-group">
          <button
            class="tool-btn"
            onmousedown={(e) => e.preventDefault()}
            onclick={onToolAction("toggleBold")}
            title="粗体"
          >B</button>
          <button
            class="tool-btn"
            onmousedown={(e) => e.preventDefault()}
            onclick={onToolAction("insertUnorderedList")}
            title="无序列表"
          >
            <svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5">
              <line x1="6.5" y1="4" x2="14" y2="4"/>
              <line x1="6.5" y1="8" x2="14" y2="8"/>
              <line x1="6.5" y1="12" x2="14" y2="12"/>
              <circle cx="3" cy="4" r="1.5" fill="currentColor" stroke="none"/>
              <circle cx="3" cy="8" r="1.5" fill="currentColor" stroke="none"/>
              <circle cx="3" cy="12" r="1.5" fill="currentColor" stroke="none"/>
            </svg>
          </button>
          <button
            class="tool-btn"
            onmousedown={(e) => e.preventDefault()}
            onclick={onToolAction("insertOrderedList")}
            title="有序列表"
          >
            <svg width="14" height="14" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5">
              <text x="1" y="5" font-size="7" fill="currentColor" stroke="none" font-family="sans-serif">1.</text>
              <line x1="6" y1="4" x2="14" y2="4"/>
              <text x="1" y="9" font-size="7" fill="currentColor" stroke="none" font-family="sans-serif">2.</text>
              <line x1="6" y1="8" x2="14" y2="8"/>
              <text x="1" y="13" font-size="7" fill="currentColor" stroke="none" font-family="sans-serif">3.</text>
              <line x1="6" y1="12" x2="14" y2="12"/>
            </svg>
          </button>
          <span class="tool-sep"></span>
          <button class="tool-btn" onclick={handlePickMedia} title="附件">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M21.44 11.05l-9.19 9.19a6 6 0 01-8.49-8.49l9.19-9.19a4 4 0 015.66 5.66l-9.2 9.19a2 2 0 01-2.83-2.83l8.49-8.48"/>
            </svg>
          </button>
          <button class="tool-btn" onclick={() => sourceValue = ""} title="来源" class:tool-active={!!sourceValue}>
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M10 13a5 5 0 007.54.54l3-3a5 5 0 00-7.07-7.07l-1.72 1.71"/>
              <path d="M14 11a5 5 0 00-7.54-.54l-3 3a5 5 0 007.07 7.07l1.71-1.71"/>
            </svg>
          </button>
        </div>
        <div class="tool-actions">
          <button class="cancel-btn" onclick={cancelCompose}>取消</button>
          <button class="save-btn" onclick={handleSave} aria-label="发送">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <polygon points="22 2 15 22 11 13 2 9 22 2"/>
              <line x1="22" y1="2" x2="11" y2="13"/>
            </svg>
          </button>
        </div>
      </div>

      <!-- Capsule type picker -->
      <CapsuleTypePicker compact selected={capsuleTypeValue} onchange={(v) => capsuleTypeValue = v} />

      <!-- Source input -->
      {#if true}
        <div class="quick-meta">
          <input
            class="quick-meta-input"
            bind:value={sourceValue}
            placeholder="来源（可选）"
            type="text"
          />
        </div>
      {/if}

      <!-- Attachments preview -->
      {#if attachments.length > 0}
        <div class="quick-attachments">
          {#each attachments as att, i}
            <div class="att-item">
              <span class="att-name">{att.fileName || att.uri.split("/").pop()}</span>
              <button class="att-remove" onclick={() => removeAttachment(i)}>×</button>
            </div>
          {/each}
        </div>
      {/if}
    </div>
  {/if}
</div>

<style>
  .quick-input-bar {
    padding: 8px 12px;
  }

  .quick-input-trigger {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
    padding: 10px 14px;
    background: hsl(var(--card));
    border: 1px dashed hsl(var(--border));
    border-radius: 10px;
    cursor: pointer;
    color: hsl(var(--muted-foreground));
    font-size: 13px;
    transition: border-color 0.15s, background 0.15s;
  }
  .quick-input-trigger:hover {
    border-color: hsl(var(--ring));
    background: hsl(var(--accent));
    color: hsl(var(--accent-foreground));
  }
  .trigger-icon {
    font-size: 18px;
    font-weight: 300;
    line-height: 1;
  }

  .quick-input-card {
    background: hsl(var(--card));
    border: 1px solid hsl(var(--border));
    border-radius: 12px;
    overflow: hidden;
  }

  .quick-editor {
    padding: 8px;
    transition: background 0.15s;
    border-radius: 4px;
  }
  .quick-editor.drop-active {
    background: hsl(var(--accent));
    outline: 2px dashed hsl(var(--ring));
    outline-offset: -2px;
  }
  .quick-editor :global(.quick-input-card .quick-editor [contenteditable]) {
    min-height: 80px;
    max-height: 40vh;
  }

  .quick-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 4px 8px;
    border-top: 1px solid hsl(var(--border));
  }
  .tool-group {
    display: flex;
    align-items: center;
    gap: 2px;
  }
  .tool-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 30px;
    height: 30px;
    border-radius: 6px;
    border: none;
    background: transparent;
    color: hsl(var(--muted-foreground));
    cursor: pointer;
    font-size: 13px;
    font-weight: 700;
  }
  .tool-btn:hover {
    background: hsl(var(--accent));
    color: hsl(var(--accent-foreground));
  }
  .tool-active {
    color: hsl(var(--primary));
  }
  .tool-sep {
    width: 1px;
    height: 18px;
    background: hsl(var(--border));
    margin: 0 4px;
  }
  .tool-actions {
    display: flex;
    align-items: center;
    gap: 4px;
  }
  .cancel-btn {
    padding: 4px 10px;
    border-radius: 6px;
    border: none;
    background: transparent;
    color: hsl(var(--muted-foreground));
    font-size: 12px;
    cursor: pointer;
  }
  .cancel-btn:hover {
    background: hsl(var(--accent));
  }
  .save-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 32px;
    height: 32px;
    border-radius: 50%;
    border: none;
    background: hsl(var(--primary));
    color: hsl(var(--primary-foreground));
    cursor: pointer;
  }
  .save-btn:active {
    transform: scale(0.93);
  }

  .quick-meta {
    padding: 4px 8px 8px;
  }
  .quick-meta-input {
    width: 100%;
    padding: 6px 10px;
    border: 1px solid hsl(var(--border));
    border-radius: 6px;
    background: hsl(var(--background));
    color: hsl(var(--foreground));
    font-size: 12px;
    outline: none;
    box-sizing: border-box;
  }
  .quick-meta-input:focus {
    border-color: hsl(var(--ring));
  }

  .quick-attachments {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    padding: 0 8px 8px;
  }
  .att-item {
    display: flex;
    align-items: center;
    gap: 4px;
    padding: 3px 8px;
    border-radius: 6px;
    background: hsl(var(--secondary));
    font-size: 11px;
  }
  .att-name {
    max-width: 120px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .att-remove {
    border: none;
    background: transparent;
    cursor: pointer;
    color: hsl(var(--muted-foreground));
    font-size: 14px;
    line-height: 1;
    padding: 0;
  }
  .att-remove:hover {
    color: hsl(var(--destructive));
  }
</style>
