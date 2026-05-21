<script lang="ts">
  import { createEventDispatcher, tick } from 'svelte';
  import { fade } from 'svelte/transition';
  import { Native } from '../bridge/native';
  import CapsuleTypePicker from './CapsuleTypePicker.svelte';

  export let isOpen: boolean = false;

  const dispatch = createEventDispatcher();

  let capsuleType: string = 'BLUE';
  let text: string = '';
  let attachments: Array<{ uri: string; mimeType: string; file?: File }> = [];
  let sending: boolean = false;
  let mounted: boolean = false;
  let slideIn: boolean = false;
  let textareaEl: HTMLTextAreaElement;
  let closeTimeout: ReturnType<typeof setTimeout> | undefined;

  // When isOpen becomes true: mount the element and animate in
  $: if (isOpen && !mounted) {
    clearTimeout(closeTimeout);
    mounted = true;
    tick().then(() => {
      requestAnimationFrame(() => {
        slideIn = true;
        textareaEl?.focus();
      });
    });
  }

  // When isOpen becomes false externally (parent un-sets bind): clean up
  $: if (!isOpen && mounted) {
    slideIn = false;
    closeTimeout = setTimeout(() => {
      mounted = false;
      text = '';
      attachments = [];
      capsuleType = 'BLUE';
    }, 150);
  }

  export function focus() {
    textareaEl?.focus();
  }

  function autoResize() {
    if (!textareaEl) return;
    textareaEl.style.height = 'auto';
    textareaEl.style.height = textareaEl.scrollHeight + 'px';
  }

  function readFileAsDataURL(file: File): Promise<string> {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result as string);
      reader.onerror = reject;
      reader.readAsDataURL(file);
    });
  }

  function disposeAttachments() {
    attachments.forEach(a => {
      if (a.uri.startsWith('blob:')) URL.revokeObjectURL(a.uri);
    });
    attachments = [];
  }

  function handleCancel() {
    if (sending) return;
    slideIn = false;
    text = '';
    disposeAttachments();
    capsuleType = 'BLUE';
    closeTimeout = setTimeout(() => {
      mounted = false;
      isOpen = false;
      dispatch('cancel');
    }, 150);
  }

  function handleTypeChange(e: CustomEvent<string>) {
    const val = e.detail;
    if (val !== 'ALL') {
      capsuleType = val;
    }
  }

  function handleBold() {
    const el = textareaEl;
    if (!el) return;
    const start = el.selectionStart;
    const end = el.selectionEnd;
    if (start == null || end == null) return;
    if (start === end) {
      const before = text.slice(0, start);
      const after = text.slice(start);
      text = before + '****' + after;
      tick().then(() => {
        el.selectionStart = el.selectionEnd = start + 2;
        el.focus();
      });
    } else {
      const selected = text.slice(start, end);
      text = text.slice(0, start) + '**' + selected + '**' + text.slice(end);
      tick().then(() => {
        el.selectionStart = end + 4;
        el.selectionEnd = end + 4;
        el.focus();
      });
    }
  }

  function handleList() {
    const el = textareaEl;
    if (!el) return;
    const pos = el.selectionStart;
    if (pos == null) return;
    const before = text.slice(0, pos);
    const after = text.slice(pos);
    text = before + '- ' + after;
    tick().then(() => {
      el.selectionStart = el.selectionEnd = pos + 2;
      el.focus();
    });
  }

  async function pickFromGallery() {
    try {
      const result = Native.pickMedia();
      if (result && result.length > 0) {
        attachments = [...attachments, ...result];
        dispatch('attachmentsChange', attachments);
        return;
      }
    } catch (err) {
      console.warn('Native pickMedia failed, using fallback', err);
    }
    // Fallback: native file input
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/*';
    input.multiple = true;
    input.onchange = () => {
      if (input.files) {
        const newItems = Array.from(input.files).map(f => ({
          uri: URL.createObjectURL(f),
          mimeType: f.type,
          file: f,
        }));
        attachments = [...attachments, ...newItems];
        dispatch('attachmentsChange', attachments);
      }
    };
    input.click();
  }

  function takePhoto() {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/*';
    input.capture = 'environment';
    input.onchange = () => {
      if (input.files && input.files[0]) {
        const file = input.files[0];
        attachments = [
          ...attachments,
          { uri: URL.createObjectURL(file), mimeType: file.type, file },
        ];
        dispatch('attachmentsChange', attachments);
      }
    };
    input.click();
  }

  function removeAttachment(index: number) {
    const removed = attachments[index];
    if (removed?.uri?.startsWith('blob:')) {
      URL.revokeObjectURL(removed.uri);
    }
    attachments = attachments.filter((_, i) => i !== index);
    dispatch('attachmentsChange', attachments);
  }

  async function handleSend() {
    if (!text.trim() || sending) return;
    sending = true;
    let saved = false;
    try {
      const capsule = {
        id: '',
        content: text.trim(),
        capsuleType,
        tags: [],
        source: 'home_list',
        attributionSource: null,
        todoItems: [],
        mediaItems: attachments.map(a => ({
          uri: a.uri,
          mimeType: a.mimeType,
          isVoice: false,
          fileName: '',
        })),
        createdAt: Date.now(),
        updatedAt: Date.now(),
      };
      const result = await Native.saveCapsule(capsule);
      const capsuleId = result.id;
      if (capsuleId && attachments.length > 0) {
        for (const att of attachments) {
          const uploadUri = att.file ? await readFileAsDataURL(att.file) : att.uri;
          await Native.addMedia(capsuleId, uploadUri, att.mimeType);
        }
      }
      saved = true;
      text = '';
      disposeAttachments();
      capsuleType = 'BLUE';
      sending = false;
      slideIn = false;
      closeTimeout = setTimeout(() => {
        mounted = false;
        isOpen = false;
        dispatch('submit');
      }, 150);
    } catch (err) {
      console.error('Save failed', err);
      sending = false;
    }
  }
</script>

{#if mounted}
  <!-- svelte-ignore a11y-no-static-element-interactions -->
  <div
    class="overlay"
    on:click|self={handleCancel}
    on:keydown={(e) => e.key === 'Escape' && handleCancel()}
    transition:fade={{ duration: { in: 200, out: 150 } }}
  >
    <div
      class="sheet"
      class:sheet-visible={slideIn}
      data-testid="quick-capture-sheet"
      role="dialog"
      aria-modal="true"
      aria-label="Quick capture"
    >
      <!-- Type picker row -->
      <div class="picker-row">
        <CapsuleTypePicker
          compact
          selected={capsuleType}
          on:change={handleTypeChange}
        />
      </div>

      <!-- Textarea -->
      <textarea
        data-testid="quick-capture-input"
        bind:this={textareaEl}
        bind:value={text}
        class="textarea"
        placeholder="What's on your mind?"
        on:input={autoResize}
        disabled={sending}
        rows={1}
      ></textarea>

      <!-- Attachment preview -->
      {#if attachments.length > 0}
        <div class="attachment-row">
          {#each attachments as att, idx}
            <div class="thumb-wrapper">
              {#if att.mimeType && att.mimeType.startsWith('image/')}
                <img src={att.uri} alt="" class="thumb" />
              {:else}
                <div class="thumb file-thumb">📄</div>
              {/if}
              <button
                class="thumb-remove"
                on:click={() => removeAttachment(idx)}
                disabled={sending}
                aria-label="Remove attachment"
              >×</button>
            </div>
          {/each}
        </div>
      {/if}

      <!-- Toolbar -->
      <div class="toolbar">
        <button
          class="tb-btn"
          on:click={pickFromGallery}
          disabled={sending}
          aria-label="Gallery"
        >🖼</button>
        <button
          class="tb-btn"
          on:click={takePhoto}
          disabled={sending}
          aria-label="Camera"
        >📷</button>
        <div class="tb-divider"></div>
        <button
          class="tb-btn"
          on:click={handleBold}
          disabled={sending}
          aria-label="Bold"
        ><b>B</b></button>
        <button
          class="tb-btn"
          on:click={handleList}
          disabled={sending}
          aria-label="List"
        >☰</button>
        <div class="tb-spacer"></div>
        <button
          class="send-btn"
          data-testid="quick-capture-submit"
          class:active={text.trim().length > 0}
          on:click={handleSend}
          disabled={!text.trim() || sending}
          aria-label="Send"
        >
          {#if sending}
            <span class="spinner"></span>
          {:else}
            ↑
          {/if}
        </button>
      </div>
    </div>
  </div>
{/if}

<style>
  .overlay {
    position: fixed;
    inset: 0;
    z-index: 100;
    background: rgba(0, 0, 0, 0.3);
    display: flex;
    align-items: flex-end;
    justify-content: center;
  }

  .sheet {
    width: 100%;
    max-height: 40%;
    background: var(--md-paper);
    border-radius: 16px 16px 0 0;
    display: flex;
    flex-direction: column;
    transform: translateY(100%);
    transition: transform 150ms cubic-bezier(0.05, 0.7, 0.1, 1.0);
    overflow: hidden;
  }

  .sheet-visible {
    transform: translateY(0);
    transition-duration: 200ms;
  }

  .picker-row {
    flex-shrink: 0;
    background: var(--md-canvas);
  }

  .textarea {
    flex: 1;
    min-height: 60px;
    width: 100%;
    border: none;
    background: var(--md-paper);
    color: var(--md-primary);
    font-size: 16px;
    line-height: 1.5;
    padding: 12px 16px;
    resize: none;
    outline: none;
    font-family: inherit;
    overflow-y: auto;
  }

  .textarea::placeholder {
    color: var(--md-notepad-hint);
  }

  .textarea:disabled {
    opacity: 0.6;
  }

  .attachment-row {
    flex-shrink: 0;
    display: flex;
    gap: 8px;
    padding: 8px 16px;
    overflow-x: auto;
    border-top: 1px solid var(--md-divider);
  }

  .thumb-wrapper {
    position: relative;
    flex-shrink: 0;
  }

  .thumb {
    width: 48px;
    height: 48px;
    border-radius: 8px;
    object-fit: cover;
    border: 1px solid var(--md-divider);
  }

  .file-thumb {
    width: 48px;
    height: 48px;
    border-radius: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    background: var(--md-gutter);
    font-size: 20px;
  }

  .thumb-remove {
    position: absolute;
    top: -5px;
    right: -5px;
    width: 18px;
    height: 18px;
    border-radius: 50%;
    background: var(--md-error);
    color: #fff;
    border: none;
    font-size: 11px;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    line-height: 1;
  }

  .thumb-remove:disabled {
    opacity: 0.5;
  }

  .toolbar {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    gap: 4px;
    padding: 8px 12px;
    border-top: 1px solid var(--md-divider);
    background: var(--md-paper);
  }

  .tb-btn {
    background: none;
    border: none;
    color: var(--md-primary);
    font-size: 18px;
    cursor: pointer;
    width: 40px;
    height: 40px;
    border-radius: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    min-width: var(--md-touch-min);
    min-height: var(--md-touch-min);
  }

  .tb-btn:active {
    background: var(--md-gutter);
  }

  .tb-btn:disabled {
    opacity: 0.3;
    cursor: default;
  }

  .tb-divider {
    width: 1px;
    height: 24px;
    background: var(--md-divider);
    margin: 0 4px;
  }

  .tb-spacer {
    flex: 1;
  }

  .send-btn {
    background: var(--md-gutter);
    color: var(--md-secondary);
    border: none;
    width: 40px;
    height: 40px;
    border-radius: 50%;
    font-size: 20px;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    min-width: var(--md-touch-min);
    min-height: var(--md-touch-min);
    opacity: 0.5;
    transition: background var(--md-duration-fast) var(--md-ease-standard),
                color var(--md-duration-fast) var(--md-ease-standard),
                opacity var(--md-duration-fast) var(--md-ease-standard);
  }

  .send-btn.active {
    opacity: 1;
    background: var(--md-accent);
    color: var(--md-top-bar-fg);
  }

  .send-btn:disabled {
    cursor: default;
  }

  .spinner {
    display: inline-block;
    width: 18px;
    height: 18px;
    border: 2px solid var(--md-top-bar-fg);
    border-top-color: transparent;
    border-radius: 50%;
    animation: spin 0.6s linear infinite;
  }

  @keyframes spin {
    to {
      transform: rotate(360deg);
    }
  }
</style>
