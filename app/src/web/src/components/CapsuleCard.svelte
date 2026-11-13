<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleListItemJson } from "../stores/capsuleStore";

  export let capsule: CapsuleListItemJson;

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

  // α2：待办进度/缩略图来自轻量 DTO 计数（C-1 修复：不再恒空）
  $: todoProgress =
    capsule.todoTotalCount > 0
      ? `${capsule.todoCompletedCount}/${capsule.todoTotalCount}`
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
      {#if capsule.hasVoice}
        <span class="card-voice" aria-label="voice">🎙</span>
      {/if}
      <span class="card-type-chip {typeClass}">{capsule.capsuleType}</span>
    </div>
  </div>
  {#if capsule.firstMediaUri}
    <div class="card-thumbnails">
      <img src={capsule.firstMediaUri} alt="" class="card-thumb" />
      {#if capsule.mediaCount > 1}
        <span class="card-more">+{capsule.mediaCount - 1}</span>
      {/if}
    </div>
  {/if}
</div>

<style>
  .capsule-card {
    display: flex;
    justify-content: space-between;
    gap: 8px;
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
  .card-body { flex: 1; min-width: 0; }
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
  .card-voice { font-size: 12px; }
  .card-thumbnails {
    display: flex;
    align-items: center;
    gap: 4px;
    margin-top: 8px;
  }
  .card-thumb {
    width: 48px;
    height: 48px;
    object-fit: cover;
    border-radius: 6px;
  }
  .card-more {
    font-size: 11px;
    color: var(--md-secondary);
  }
</style>
