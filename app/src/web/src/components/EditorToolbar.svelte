<script lang="ts">
  import { createEventDispatcher } from "svelte";

  export let capsuleType: string = "BLUE";

  const dispatch = createEventDispatcher();
</script>

<div class="toolbar">
  <button class="tb-btn" on:click={() => dispatch("back")} aria-label="Back">←</button>
  <span class="tb-title">Edit</span>
  <div class="tb-actions">
    <button class="tb-btn" on:click={() => dispatch("bold")} aria-label="Bold">B</button>
    <button class="tb-btn" on:click={() => dispatch("attach")} aria-label="Attach">📎</button>
    <button class="tb-btn primary" on:click={() => dispatch("done")} aria-label="Done">Done</button>
  </div>
</div>

<style>
  .toolbar {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 12px 16px;
    padding-top: max(12px, env(safe-area-inset-top));
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
  }
  .tb-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 18px;
    cursor: pointer;
    padding: 6px 10px;
    border-radius: 8px;
    min-width: var(--md-touch-min);
    min-height: var(--md-touch-min);
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .tb-btn:active { background: rgba(255,255,255,0.15); }
  .tb-btn.primary {
    background: var(--md-blue);
    font-size: 14px;
    font-weight: 600;
    padding: 6px 16px;
    border-radius: 8px;
  }
  .tb-title { flex: 1; font-weight: 600; font-size: 16px; text-align: center; }
  .tb-actions { display: flex; gap: 4px; }
</style>
