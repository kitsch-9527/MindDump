<script lang="ts">
  import { createEventDispatcher } from "svelte";

  // 08 号 T2.1：顶栏重排 —— 相册/拍照移入编辑器「⋯更多」面板（SiyuanEditor.pickMedia 直调），
  // 本栏只留 返回 / 标题 / 删除 / 完成 pill。
  const dispatch = createEventDispatcher<{
    back: void;
    done: void;
    delete: void;
  }>();
</script>

<!-- S4（D-09/15 §4.8）：back / 编辑 / 删除 / 完成 pill；全 44dp 命中；SVG 禁 emoji。 -->
<div class="toolbar">
  <button class="tb-btn" on:click={() => dispatch("back")} aria-label="返回">
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg>
  </button>
  <span class="tb-title">编辑</span>
  <div class="tb-actions">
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
    height: 36px;
    padding: 0 16px;
    border-radius: var(--md-r-pill);
    position: relative;
    min-width: 0;
    min-height: 0;
  }
  /* 36px 视觉 pill：命中区外扩到 ≥44px（N1-10 教训，同 chips 手法） */
  .tb-btn.primary::after {
    content: "";
    position: absolute;
    inset: -4px -6px;
  }
  .tb-title { flex: 1; font-weight: 600; font-size: 16px; text-align: center; }
  .tb-actions { display: flex; gap: 4px; align-items: center; }
  /* 窄屏 ≤380px：标题让位给操作区（设计稿 §7.1 窄卡档） */
  @media (max-width: 380px) {
    .tb-title { display: none; }
  }
</style>
