<script lang="ts">
  import { mediaSheet, closeMediaSheet } from "../stores/mediaSheetStore";
  import { Native } from "../bridge/native";
  import { openPhotoViewer } from "../lib/photoViewer";

  /**
   * 全局图片列表弹层（D-14）：多图胶囊从卡片缩略图进入，
   * 点选任意一张 → PhotoSwipe 全屏浏览（可左右滑动查看全部）。
   * 挂载在 app 根（main.ts），z-index 高于页面与侧边栏。
   */
  let uris: string[] = [];
  let loading = false;
  let loadedFor = "";

  $: if ($mediaSheet.open && $mediaSheet.capsuleId !== loadedFor) {
    loadedFor = $mediaSheet.capsuleId;
    uris = [];
    void fetchAll($mediaSheet.capsuleId);
  }

  async function fetchAll(capsuleId: string): Promise<void> {
    if (!capsuleId) return;
    loading = true;
    try {
      const { items } = await Native.getMediaItems(capsuleId);
      uris = (items || []).map((m) => m.uri).filter(Boolean);
    } catch (e) {
      console.warn("[MindDump] load media list failed", e);
    } finally {
      loading = false;
    }
  }

  async function openAt(index: number): Promise<void> {
    const list = uris.slice();
    closeMediaSheet();
    await openPhotoViewer(list.map((src) => ({ src })), index);
  }

  function onMaskClick(e: MouseEvent): void {
    if (e.target === e.currentTarget) closeMediaSheet();
  }

  function onMaskPointerUp(e: PointerEvent): void {
    if (e.target === e.currentTarget) closeMediaSheet();
  }
</script>

{#if $mediaSheet.open}
  <div
    class="media-mask"
    role="dialog"
    aria-modal="true"
    aria-label="图片列表"
    on:click={onMaskClick}
    on:pointerup={onMaskPointerUp}
  >
    <div class="media-sheet">
      <header class="sheet-head">
        <span>图片 · {$mediaSheet.count}</span>
        <button
          class="sheet-close"
          on:pointerup|stopPropagation|preventDefault={closeMediaSheet}
          on:click|stopPropagation={closeMediaSheet}
        >关闭</button>
      </header>
      {#if loading && uris.length === 0}
        <p class="loading">加载中…</p>
      {:else}
        <div class="media-grid">
          {#each uris as u, i (u + i)}
            <button class="grid-item" on:click={() => openAt(i)} aria-label={`查看第 ${i + 1} 张`}>
              <img src={u} alt="" loading="lazy" draggable="false" />
            </button>
          {/each}
        </div>
      {/if}
    </div>
  </div>
{/if}

<style>
  .media-mask {
    position: fixed;
    inset: 0;
    background: rgba(0, 0, 0, 0.32);
    display: flex;
    align-items: flex-end;
    z-index: 120000; /* 高于 PhotoSwipe(100000)：残留查看器也不会挡住关闭 */
  }
  .media-sheet {
    width: 100%;
    max-height: 70%;
    overflow-y: auto;
    background: var(--md-surface);
    border-radius: var(--md-r-sheet) var(--md-r-sheet) 0 0;
    padding: 16px 16px max(16px, env(safe-area-inset-bottom));
  }
  .sheet-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 12px;
    font: var(--md-t-titleL);
    color: var(--md-fg);
  }
  .sheet-close {
    border: none;
    background: none;
    color: var(--md-accent);
    font-size: 15px;
    min-width: 88px;
    min-height: var(--md-touch-min);
    padding: 8px 12px;
    border-radius: var(--md-r-pill);
    touch-action: manipulation;
  }
  .loading { color: var(--md-fg2); padding: 24px; text-align: center; }
  .media-grid {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: 6px;
  }
  .grid-item {
    padding: 0;
    border: none;
    background: var(--md-divider);
    border-radius: 8px;
    overflow: hidden;
    aspect-ratio: 1;
    cursor: zoom-in;
  }
  .grid-item img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
  }
</style>
