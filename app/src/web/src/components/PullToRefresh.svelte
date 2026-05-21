<script lang="ts">
  import {
    calcDisplacement,
    nextState,
    PULL_THRESHOLD,
    MAX_PULL,
    type PullState,
  } from "../lib/pullToRefresh";

  export let onRefresh: () => Promise<void> = async () => {};

  let state: PullState = "idle";
  let displacement = 0;
  let startY = 0;
  let active = false;

  function handleTouchStart(e: TouchEvent) {
    const scrollContainer = (e.currentTarget as HTMLElement)?.parentElement;
    if (scrollContainer && scrollContainer.scrollTop > 0) return;

    active = true;
    startY = e.touches[0].clientY;
  }

  function handleTouchMove(e: TouchEvent) {
    if (!active || state === "loading") return;

    const raw = calcDisplacement(startY, e.touches[0].clientY);
    displacement = Math.min(raw, MAX_PULL);
    state = nextState(displacement, false);

    if (displacement > 0) {
      e.preventDefault();
    }
  }

  async function handleTouchEnd() {
    if (!active) return;
    active = false;

    if (state === "threshold") {
      state = "loading";
      try {
        await onRefresh();
      } finally {
        state = "idle";
        displacement = 0;
      }
    } else {
      state = "idle";
      displacement = 0;
    }
  }
</script>

<div
  class="ptr-wrapper"
  data-testid="pull-to-refresh"
  on:touchstart={handleTouchStart}
  on:touchmove={handleTouchMove}
  on:touchend={handleTouchEnd}
>
  {#if displacement > 0 || state === "loading"}
    <div
      class="ptr-indicator"
      style="transform: translateY({displacement - 56}px); opacity: {Math.min(displacement / 30, 1)}"
    >
      {#if state === "loading"}
        <div class="ptr-spinner ptr-spinning" />
      {:else if state === "threshold"}
        <div class="ptr-spinner" />
      {:else}
        <svg class="ptr-arrow" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5">
          <path d="M12 5v14M5 12l7 7 7-7"/>
        </svg>
      {/if}
    </div>
  {/if}
  <div
    class="ptr-content"
    style="transform: translateY({displacement}px); transition: {state === 'idle' || !active ? 'transform 0.25s ease' : 'none'}"
  >
    <slot />
  </div>
</div>

<style>
  .ptr-wrapper {
    position: relative;
    overflow: hidden;
    touch-action: pan-x;
  }
  .ptr-indicator {
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    height: 56px;
    display: flex;
    align-items: center;
    justify-content: center;
    pointer-events: none;
    z-index: 5;
  }
  .ptr-spinner {
    width: 24px;
    height: 24px;
    border: 3px solid var(--md-meta-muted);
    border-top-color: var(--md-accent);
    border-radius: 50%;
  }
  .ptr-spinning {
    animation: ptr-spin 0.8s linear infinite;
  }
  @keyframes ptr-spin {
    to { transform: rotate(360deg); }
  }
  .ptr-arrow {
    color: var(--md-secondary);
  }
  .ptr-content {
    position: relative;
    z-index: 1;
    will-change: transform;
  }
</style>
