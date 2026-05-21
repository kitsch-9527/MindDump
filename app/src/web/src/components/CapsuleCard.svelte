<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleItem } from "../stores/capsuleStore";
  import { capsuleDisplayLabel } from "../stores/capsuleStore";
  import { Native } from "../bridge/native";
  import { setupSwipe } from "../lib/touchActions";

  export let capsule: CapsuleItem;

  const dispatch = createEventDispatcher();
  const typeClass = `md-chip-${capsule.capsuleType.toLowerCase()}`;
  const stripeClass = `md-stripe-${capsule.capsuleType.toLowerCase()}`;

  function formatTime(ts: number): string {
    const d = new Date(ts);
    return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }

  function previewText(content: string): string {
    return content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120);
  }

  const todoProgress = capsule.todoItems?.length
    ? `${capsule.todoItems.filter(t => t.completed).length}/${capsule.todoItems.length}`
    : "";

  // --- swipe-to-delete ---
  let startX = 0;
  let startY = 0;
  let swipeX = 0;
  let isSwiping = false;
  let isOpen = false;

  function handleTouchStart(e: TouchEvent) {
    startX = e.touches[0].clientX;
    startY = e.touches[0].clientY;
    isSwiping = false;
    if (isOpen) {
      swipeX = 0;
      isOpen = false;
    }
  }

  function handleTouchMove(e: TouchEvent) {
    if (isOpen) return;
    const dx = e.touches[0].clientX - startX;
    const dy = e.touches[0].clientY - startY;
    if (Math.abs(dx) < Math.abs(dy) && !isSwiping) return;
    isSwiping = true;
    swipeX = Math.max(0, Math.min(dx, 80));
  }

  function handleTouchEnd() {
    if (!isSwiping) return;
    if (swipeX >= 40) {
      swipeX = 80;
      isOpen = true;
    } else {
      swipeX = 0;
    }
  }

  async function handleDelete(e: Event) {
    e.stopPropagation();
    await Native.deleteCapsule(capsule.id);
    swipeX = 0;
    isOpen = false;
    dispatch("deleted");
  }
</script>

<div class="card-wrapper">
  <button class="delete-btn" on:click={handleDelete} aria-label="Delete capsule">
    删除
  </button>
  <!-- svelte-ignore a11y-no-static-element-interactions -->
  <div
    class="capsule-card {stripeClass}"
    data-testid="capsule-card-{capsule.id}"
    role="button"
    tabindex="0"
    use:setupSwipe={{ onStart: handleTouchStart, onMove: handleTouchMove, onEnd: handleTouchEnd }}
    on:click={() => { if (!isSwiping && !isOpen) dispatch("open"); }}
    on:keydown={(e) => e.key === 'Enter' && dispatch("open")}
    style="transform: translateX({swipeX}px); transition: {isSwiping ? 'none' : 'transform 0.2s ease'}"
  >
    <div class="card-header">
      <span class="card-time">{formatTime(capsule.updatedAt)}</span>
      <span class="card-type-chip {typeClass}">{capsuleDisplayLabel(capsule.capsuleType)}</span>
    </div>
    <div class="card-body">
      <p class="card-preview">{previewText(capsule.content)}</p>
      {#if todoProgress}
        <div class="card-todo-progress">{todoProgress}</div>
      {/if}
    </div>
    {#if capsule.mediaItems?.length}
      <div class="card-thumbnails">
        {#each capsule.mediaItems.slice(0, 3) as media}
          <img src={media.uri} alt="" class="card-thumb" />
        {/each}
      </div>
    {/if}
  </div>
</div>

<style>
  .capsule-card {
    touch-action: pan-y;
    border-left: var(--md-color-stripe-width) solid var(--md-divider);
    background: var(--md-paper);
    padding: 12px 16px;
    border-radius: 0 8px 8px 0;
    box-shadow: var(--md-card-shadow);
    cursor: pointer;
    min-height: var(--md-capsule-min-height);
    position: relative;
    z-index: 1;
  }
  .capsule-card:active { transform: scale(0.98); }
  .card-wrapper {
    position: relative;
    overflow: hidden;
    margin: 4px 0;
    border-radius: 0 8px 8px 0;
  }
  .delete-btn {
    position: absolute;
    left: 0;
    top: 0;
    bottom: 0;
    width: 72px;
    background: #e53935;
    color: #fff;
    border: none;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    z-index: 0;
  }
  .delete-btn:active {
    background: #c62828;
  }
  .card-body { flex: 1; }
  .card-header {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 4px;
    font-size: 12px;
    color: var(--md-secondary);
  }
  .card-preview {
    font-size: 14px;
    color: var(--md-primary);
    line-height: 1.5;
    display: -webkit-box;
    -webkit-line-clamp: 3;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
  .card-todo-progress {
    margin-top: 4px;
    font-weight: 600;
    font-size: 12px;
    color: var(--md-orange);
  }
  .card-type-chip {
    font-size: 10px;
    padding: 2px 6px;
    border-radius: 4px;
    font-weight: 600;
  }
  .card-thumbnails {
    display: flex;
    gap: 4px;
    margin-top: 8px;
    overflow-x: auto;
  }
  .card-thumb {
    width: 48px;
    height: 48px;
    object-fit: cover;
    border-radius: 6px;
  }
</style>
