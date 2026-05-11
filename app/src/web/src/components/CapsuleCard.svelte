<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleItem } from "../stores/capsuleStore";
  import { capsuleDisplayLabel } from "../stores/capsuleStore";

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
</script>

<div class="capsule-card {stripeClass}" role="button" tabindex="0" on:click={() => dispatch("open")} on:keydown={(e) => e.key === 'Enter' && dispatch("open")}>
  <div class="card-body">
    <p class="card-preview">{previewText(capsule.content)}</p>
    <div class="card-meta">
      <span class="card-time">{formatTime(capsule.updatedAt)}</span>
      {#if todoProgress}
        <span class="card-todo-progress">{todoProgress}</span>
      {/if}
      <span class="card-type-chip {typeClass}">{capsuleDisplayLabel(capsule.capsuleType)}</span>
    </div>
  </div>
  {#if capsule.mediaItems?.length}
    <div class="card-thumbnails">
      {#each capsule.mediaItems.slice(0, 3) as media}
        <img src={media.uri} alt="" class="card-thumb" />
      {/each}
    </div>
  {/if}
</div>

<style>
  .capsule-card {
    border-left: var(--md-color-stripe-width) solid var(--md-divider);
    background: var(--md-paper);
    padding: 12px 16px;
    margin: 4px 0;
    border-radius: 0 8px 8px 0;
    box-shadow: var(--md-card-shadow);
    cursor: pointer;
    transition: transform var(--md-duration-fast) var(--md-ease-standard);
    min-height: var(--md-capsule-min-height);
  }
  .capsule-card:active { transform: scale(0.98); }
  .card-body { flex: 1; }
  .card-preview {
    font-size: 14px;
    color: var(--md-primary);
    line-height: 1.5;
    display: -webkit-box;
    -webkit-line-clamp: 3;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
  .card-meta {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-top: 6px;
    font-size: 12px;
    color: var(--md-secondary);
  }
  .card-type-chip {
    font-size: 10px;
    padding: 2px 6px;
    border-radius: 4px;
    font-weight: 600;
  }
  .card-todo-progress {
    font-weight: 600;
    color: var(--md-orange);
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
