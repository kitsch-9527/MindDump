<script lang="ts">
  import { openPhotoViewer } from "../lib/photoViewer";
  import { openMediaSheet } from "../stores/mediaSheetStore";

  /**
   * 卡片媒体区（D-14 图片浏览）：
   * - 单图：轻点/长按缩略图 → 直接全屏预览（PhotoSwipe）；
   * - 多图：轻点/长按 → 全局图片列表（MediaSheet，body 级）→ 点选后全屏浏览；
   * - 微缩略图：1 张单图；2–4 张 2×2 宫格；>4 张第 4 格 +N；
   * - 禁用系统长按菜单/拖拽，避免与自定义长按手势冲突。
   */
  export let capsuleId: string;
  export let previewUris: string[] = [];
  export let firstMediaUri: string | null = null;
  export let mediaCount: number = 0;

  $: uris = (previewUris && previewUris.length
    ? previewUris
    : firstMediaUri
      ? [firstMediaUri]
      : []
  ).filter(Boolean);
  $: isMulti = mediaCount > 1;

  async function openSingle(): Promise<void> {
    if (!uris.length) return;
    await openPhotoViewer([{ src: uris[0] }], 0);
  }

  function openList(): void {
    // 列表在全局层渲染（不受卡片 transform 层级影响）
    openMediaSheet(capsuleId, mediaCount || uris.length);
  }

  // 手势：轻点或长按 450ms 触发；拖动（滚动）不触发
  let pressTimer: ReturnType<typeof setTimeout> | null = null;
  let startX = 0;
  let startY = 0;
  let moved = false;
  let openedByLongPress = false;

  function clearPress(): void {
    if (pressTimer) {
      clearTimeout(pressTimer);
      pressTimer = null;
    }
  }

  function trigger(): void {
    if (isMulti) openList();
    else void openSingle();
  }

  function onPointerDown(e: PointerEvent): void {
    e.stopPropagation();
    if (!uris.length) return;
    moved = false;
    openedByLongPress = false;
    startX = e.clientX;
    startY = e.clientY;
    clearPress();
    pressTimer = setTimeout(() => {
      pressTimer = null;
      openedByLongPress = true;
      trigger();
    }, 450);
  }

  function onPointerMove(e: PointerEvent): void {
    if (Math.abs(e.clientX - startX) > 8 || Math.abs(e.clientY - startY) > 8) {
      moved = true;
      clearPress();
    }
  }

  function onPointerUp(e: PointerEvent): void {
    e.stopPropagation();
    clearPress();
    if (moved || openedByLongPress) return;
    trigger();
  }

  function onKeydown(e: KeyboardEvent): void {
    if (e.key === "Enter" || e.key === " ") {
      e.preventDefault();
      e.stopPropagation();
      trigger();
    }
  }
</script>

<!-- 缩略图区（阻止冒泡：不打开编辑器；contextmenu 阻止系统长按菜单） -->
<div
  class="card-media"
  class:multi={isMulti}
  role="button"
  tabindex="0"
  aria-label={isMulti ? `查看 ${mediaCount} 张图片` : "查看图片"}
  on:pointerdown={onPointerDown}
  on:pointermove={onPointerMove}
  on:pointerup={onPointerUp}
  on:pointercancel={clearPress}
  on:pointerleave={clearPress}
  on:click|stopPropagation
  on:contextmenu|preventDefault
  on:keydown={onKeydown}
>
  {#if isMulti}
    <div class="mini-grid" class:two={uris.length === 2} class:three={uris.length === 3}>
      {#each uris.slice(0, 4) as u, i (u + i)}
        <span class="cell"><img src={u} alt="" loading="lazy" draggable="false" /></span>
      {/each}
      {#if mediaCount > 4 && uris.length >= 4}
        <span class="more-overlay" aria-hidden="true">+{mediaCount - 4}</span>
      {/if}
    </div>
  {:else if uris.length}
    <img class="single" src={uris[0]} alt="" loading="lazy" draggable="false" />
  {/if}
</div>

<style>
  .card-media {
    flex: none;
    display: flex;
    align-items: center;
    justify-content: center;
    cursor: zoom-in;
    -webkit-tap-highlight-color: transparent;
    -webkit-touch-callout: none;
    -webkit-user-select: none;
    user-select: none;
    touch-action: manipulation;
  }
  .single {
    width: 48px;
    height: 48px;
    object-fit: cover;
    border-radius: 8px;
    display: block;
  }
  .mini-grid {
    position: relative;
    width: 56px;
    height: 56px;
    display: grid;
    grid-template-columns: 1fr 1fr;
    grid-template-rows: 1fr 1fr;
    gap: 2px;
  }
  .mini-grid.two { grid-template-columns: 1fr 1fr; grid-template-rows: 1fr; }
  .mini-grid.three .cell:first-child { grid-row: span 2; }
  .cell {
    overflow: hidden;
    border-radius: 3px;
    background: var(--md-divider);
  }
  .cell:first-child { border-top-left-radius: 8px; border-bottom-left-radius: 8px; }
  .cell:last-child { border-bottom-right-radius: 8px; }
  .cell img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
    pointer-events: none;
  }
  .more-overlay {
    position: absolute;
    right: 0;
    bottom: 0;
    min-width: 18px;
    height: 18px;
    padding: 0 4px;
    border-radius: 9px;
    background: rgba(0, 0, 0, 0.62);
    color: #fff;
    font-size: 10px;
    line-height: 18px;
    text-align: center;
  }
</style>
