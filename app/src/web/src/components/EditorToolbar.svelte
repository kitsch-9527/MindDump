<script lang="ts">
  import { createEventDispatcher } from "svelte";

  const dispatch = createEventDispatcher<{
    back: void;
    gallery: void;
    camera: void;
    done: void;
    delete: void;
  }>();
</script>

<!-- S4（D-09/15 §4.8）：back / 编辑 / 相册 / 拍照 / 删除 / 完成 pill；全 44dp；SVG 禁 emoji。 -->
<div class="toolbar">
  <button class="tb-btn" on:click={() => dispatch("back")} aria-label="返回">
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg>
  </button>
  <span class="tb-title">编辑</span>
  <div class="tb-actions">
    <button class="tb-btn" on:click={() => dispatch("gallery")} aria-label="从相册选择">
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"/></svg>
    </button>
    <button class="tb-btn" on:click={() => dispatch("camera")} aria-label="拍照">
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 5h-3.17L15 3H9L7.17 5H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-8 13c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.65 0-3 1.35-3 3s1.35 3 3 3 3-1.35 3-3-1.35-3-3-3z"/></svg>
    </button>
    <button class="tb-btn" on:click={() => dispatch("delete")} aria-label="删除">
      <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>
    </button>
    <button class="tb-btn primary" on:click={() => dispatch("done")} aria-label="完成">完成</button>
  </div>
</div>

<style>
  .toolbar {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 8px 16px;
    padding-top: max(8px, env(safe-area-inset-top));
    background: var(--md-canvas);
    color: var(--md-fg);
  }
  .tb-btn {
    background: none;
    border: none;
    color: var(--md-fg2);
    cursor: pointer;
    border-radius: 12px;
    min-width: var(--md-touch-min);
    min-height: var(--md-touch-min);
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .tb-btn svg { width: 22px; height: 22px; fill: currentColor; }
  .tb-btn:active { background: var(--md-divider); }
  .tb-btn.primary {
    background: var(--md-accent);
    color: #fff;
    font-size: 14px;
    font-weight: 600;
    padding: 0 18px;
    border-radius: var(--md-r-pill);
  }
  .tb-title { flex: 1; font-weight: 600; font-size: 16px; text-align: center; }
  .tb-actions { display: flex; gap: 4px; align-items: center; }
</style>
