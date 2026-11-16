<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleListItemJson } from "../stores/capsuleStore";
  import { previewFromContent } from "../lib/preview";
  import { highlightText } from "../lib/highlight";
  import { colorVarOf, labelOf } from "../lib/typeLabels";
  import CardMedia from "./CardMedia.svelte";

  export let capsule: CapsuleListItemJson;
  /** D-10：当前搜索词（父级传入，用于命中高亮）。 */
  export let searchQuery: string = "";

  const dispatch = createEventDispatcher<{ open: void; togglePin: void }>();

  $: typeLabel = labelOf(capsule.capsuleType);
  $: typeVar = colorVarOf(capsule.capsuleType);
  $: previewHtml = highlightText(previewFromContent(capsule.content, 120), searchQuery);

  function formatTime(ts: number): string {
    const d = new Date(ts);
    const p = (n: number) => String(n).padStart(2, "0");
    return `${p(d.getHours())}:${p(d.getMinutes())}`;
  }

  // α2：待办进度来自轻量 DTO 计数（C-1 修复）
  $: todoProgress =
    capsule.todoTotalCount > 0
      ? `${capsule.todoCompletedCount}/${capsule.todoTotalCount}`
      : "";

  function handleKeydown(e: KeyboardEvent) {
    if (e.key === "Enter") dispatch("open");
    if (e.key === " ") {
      e.preventDefault();
      dispatch("open");
    }
  }
</script>

<!-- S3（D-10/15 §①）：surface 白卡 rCard 16 + 左缘色条 4dp + 色点中文徽标（不做整卡填充）；
     布局：正文区 | 缩略图 | 置顶按钮（置顶固定最右，缩略图在其左侧）；
     📌 置顶按钮接线 togglePinned；🎙→SVG（禁 emoji）；键盘 Space 支持（CC-7）。 -->
<div class="capsule-card" role="button" tabindex="0" style={`--stripe:${typeVar}`}
     on:click={() => dispatch("open")} on:keydown={handleKeydown}>
  <div class="card-body">
    <p class="card-preview">{@html previewHtml}</p>
    <div class="card-meta">
      <span class="card-time">{formatTime(capsule.updatedAt)}</span>
      {#if todoProgress}
        <span class="card-todo-progress">{todoProgress}</span>
      {/if}
      {#if capsule.hasVoice}
        <svg class="card-voice" viewBox="0 0 24 24" aria-label="含录音" role="img">
          <path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.91-3c-.49 0-.9.36-.98.85C16.52 14.2 14.47 16 12 16s-4.52-1.8-4.93-4.15c-.08-.49-.49-.85-.98-.85-.61 0-1.09.54-1 1.14.49 3 2.89 5.35 5.91 5.78V20c0 .55.45 1 1 1s1-.45 1-1v-2.08c3.02-.43 5.42-2.78 5.91-5.78.1-.6-.39-1.14-1-1.14z"/>
        </svg>
      {/if}
      <span class="card-type-badge" style={`--c:${typeVar}`}>
        <span class="badge-dot" aria-hidden="true"></span>{typeLabel}
      </span>
    </div>
  </div>
  <div class="card-trailing">
    {#if capsule.mediaCount > 0}
      <CardMedia
        capsuleId={capsule.id}
        previewUris={capsule.mediaPreviewUris || []}
        firstMediaUri={capsule.firstMediaUri}
        mediaCount={capsule.mediaCount}
      />
    {/if}
    <button
      class="pin-btn"
      class:pinned={capsule.isPinned}
      aria-label={capsule.isPinned ? "取消置顶" : "置顶"}
      aria-pressed={capsule.isPinned}
      on:click|stopPropagation={() => dispatch("togglePin")}
    >
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 9V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z"/></svg>
    </button>
  </div>
</div>

<style>
  .capsule-card {
    display: flex;
    justify-content: space-between;
    gap: 8px;
    border-left: var(--md-color-stripe-width) solid var(--stripe, var(--md-divider));
    background: var(--md-surface);
    padding: 12px 16px;
    margin: 4px 0;
    border-radius: 0 var(--md-r-card) var(--md-r-card) 0;
    box-shadow: var(--md-paper-shadow);
    cursor: pointer;
    transition: transform var(--md-duration-fast) var(--md-ease-standard);
    min-height: var(--md-capsule-min-height);
    animation: card-in var(--md-duration-medium) var(--md-ease-decelerate) backwards;
  }
  .capsule-card:active { transform: scale(0.98); }
  @keyframes card-in {
    from { opacity: 0; transform: translateY(8px); }
    to { opacity: 1; transform: none; }
  }
  @media (prefers-reduced-motion: reduce) {
    .capsule-card { animation: none; }
  }
  .card-body { flex: 1; min-width: 0; }
  /* 右侧尾部：缩略图在左，置顶按钮固定最右 */
  .card-trailing {
    display: flex;
    align-items: center;
    gap: 8px;
    flex: none;
  }
  .card-preview {
    font-size: 14px;
    color: var(--md-fg);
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
    color: var(--md-fg2);
  }
  .card-type-badge {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    font-size: 11px;
    font-weight: 600;
    color: var(--c);
    border: 1px solid var(--c);
    border-radius: var(--md-r-pill);
    padding: 2px 8px;
    white-space: nowrap;
  }
  .badge-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--c); }
  .card-todo-progress { font-weight: 600; color: var(--md-orange); }
  .card-voice { width: 14px; height: 14px; fill: var(--md-fg3); flex: none; }
  .pin-btn {
    min-width: 44px;
    min-height: 44px;
    margin-top: -6px;
    margin-bottom: -6px;
    border: none;
    background: none;
    border-radius: 10px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    color: var(--md-fg3);
    flex: none;
  }
  .pin-btn svg { width: 18px; height: 18px; fill: currentColor; }
  .pin-btn.pinned { color: var(--md-orange); }
  .pin-btn:active { background: var(--md-divider); }
</style>
