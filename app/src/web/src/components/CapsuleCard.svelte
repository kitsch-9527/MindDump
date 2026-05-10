<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleItem } from "../stores/capsuleStore";

  export let capsule: CapsuleItem;
  export let swipedId: string | null = null;

  const dispatch = createEventDispatcher();
  const stripeClass = `md-stripe-${capsule.capsuleType.toLowerCase()}`;
  const typeClass = `md-chip-${capsule.capsuleType.toLowerCase()}`;
  const REVEAL_WIDTH = 80;

  let touchStartX = 0;
  let touchCurrentX = 0;
  let isSwiping = false;
  let cardOffset = 0;
  let isAnimatingOut = false;

  function formatTime(ts: number): string {
    const d = new Date(ts);
    return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }

  function previewText(content: string): string {
    return content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120);
  }

  const sortedTodoItems = capsule.todoItems
    ? [...capsule.todoItems].sort((a, b) => {
        if (a.completed !== b.completed) return a.completed ? 1 : -1;
        return a.order - b.order;
      })
    : [];

  const todoPreview = sortedTodoItems.slice(0, 3);
  const totalTodos = capsule.todoItems?.length || 0;
  const completedTodos = capsule.todoItems?.filter(t => t.completed).length || 0;
  const todoProgressPct = totalTodos > 0 ? (completedTodos / totalTodos) * 100 : 0;
  const remainingTodos = sortedTodoItems.length > 3 ? sortedTodoItems.length - 3 : 0;

  // Close if another card was swiped open
  $: if (swipedId !== capsule.id && cardOffset > 0) {
    cardOffset = 0;
  }

  function handleTouchStart(e: TouchEvent) {
    if (isAnimatingOut) return;
    touchStartX = e.touches[0].clientX;
    touchCurrentX = touchStartX;
    isSwiping = true;
  }

  function handleTouchMove(e: TouchEvent) {
    if (!isSwiping || isAnimatingOut) return;
    touchCurrentX = e.touches[0].clientX;
    const delta = touchCurrentX - touchStartX;
    // Only right swipe (positive delta)
    if (delta <= 0 && cardOffset <= 0) {
      cardOffset = 0;
      return;
    }
    const newOffset = Math.min(delta, REVEAL_WIDTH);
    if (newOffset > 0 && newOffset !== cardOffset) {
      e.preventDefault(); // prevent scroll while swiping right
    }
    cardOffset = Math.max(0, newOffset);
  }

  function handleTouchEnd() {
    if (!isSwiping || isAnimatingOut) return;
    isSwiping = false;
    const delta = touchCurrentX - touchStartX;
    if (delta > REVEAL_WIDTH * 0.5) {
      cardOffset = REVEAL_WIDTH;
      dispatch("swipeOpen", capsule.id);
    } else {
      cardOffset = 0;
      dispatch("swipeClose");
    }
  }

  function handleDelete(e: MouseEvent) {
    e.stopPropagation();
    isAnimatingOut = true;
    dispatch("delete", capsule.id);
  }

  function handleTap() {
    if (cardOffset > 0) {
      cardOffset = 0;
      dispatch("swipeClose");
      return;
    }
    if (!isAnimatingOut) {
      dispatch("open");
    }
  }
</script>

<!-- svelte-ignore a11y-no-static-element-interactions a11y-click-events-have-key-events -->
<div
  class="relative overflow-hidden mx-2 my-1 rounded-r-lg"
  class:deleting={isAnimatingOut}
  on:touchstart|nonpassive={handleTouchStart}
  on:touchmove|nonpassive={handleTouchMove}
  on:touchend={handleTouchEnd}
>
  <!-- Delete button (behind card on left) -->
  <div
    class="absolute inset-y-0 left-0 flex items-center justify-center bg-red-500 text-white font-medium text-sm cursor-pointer select-none rounded-l-lg"
    style="width: {REVEAL_WIDTH}px;"
    on:click={handleDelete}
    role="button"
    tabindex="-1"
  >
    <span class="flex flex-col items-center gap-0.5">
      <svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
        <path d="M3 6h18M19 6v14a2 2 0 01-2 2H7a2 2 0 01-2-2V6M8 6V4a2 2 0 012-2h4a2 2 0 012 2v2"/>
      </svg>
      <span>删除</span>
    </span>
  </div>

  <!-- Card -->
  <!-- svelte-ignore a11y-no-static-element-interactions a11y-click-events-have-key-events -->
  <div
    class="border-l-[4px] bg-card text-card-foreground shadow-sm px-4 py-3 rounded-r-lg cursor-pointer relative {stripeClass}"
    class:active-scale={cardOffset === 0}
    style="transform: translateX({cardOffset}px); transition: {isSwiping ? 'none' : 'transform 0.25s ease'};"
    role="button"
    tabindex="0"
    on:click={handleTap}
    on:keydown={(e) => e.key === 'Enter' && handleTap()}
  >
    <div>
      <p class="text-sm text-foreground leading-relaxed line-clamp-3">{previewText(capsule.content)}</p>
      {#if capsule.todoItems?.length}
        <div class="mt-2 space-y-1">
          <div class="flex items-center gap-2">
            <div class="flex-1 h-1.5 rounded-full bg-muted overflow-hidden">
              <div class="h-full bg-[var(--md-orange)] rounded-full transition-all" style="width: {todoProgressPct}%"></div>
            </div>
            <span class="text-[10px] text-muted-foreground font-medium">{completedTodos}/{totalTodos}</span>
          </div>
          <div class="space-y-0.5">
            {#each todoPreview as item}
              <div class="flex items-center gap-1.5 text-xs {item.completed ? 'text-muted-foreground line-through' : 'text-foreground'}">
                <span class="text-[10px]">{item.completed ? '☑' : '☐'}</span>
                <span class="truncate">{item.text}</span>
              </div>
            {/each}
            {#if remainingTodos > 0}
              <div class="text-[10px] text-muted-foreground pl-4">+{remainingTodos} 更多</div>
            {/if}
          </div>
        </div>
      {/if}
      <div class="flex items-center gap-2 mt-1.5 text-xs text-muted-foreground">
        <span>{formatTime(capsule.updatedAt)}</span>
        <span class="inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold {typeClass}">{capsule.capsuleType}</span>
      </div>
    </div>
    {#if capsule.mediaItems?.length}
      <div class="flex gap-1 mt-2 overflow-x-auto">
        {#each capsule.mediaItems.slice(0, 3) as media}
          {#if media.uri}
            <img src={media.uri} alt="" class="w-12 h-12 rounded-md object-cover border border-border shrink-0" />
          {/if}
        {/each}
      </div>
    {/if}
  </div>
</div>

<style>
  .deleting {
    animation: slideOutLeft 0.3s ease forwards;
  }
  @keyframes slideOutLeft {
    to {
      opacity: 0;
      transform: translateX(-100%);
    }
  }
  .active-scale:active {
    transform: scale(0.98);
  }
</style>
