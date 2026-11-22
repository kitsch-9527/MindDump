<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import { swipeCell } from "../lib/swipeCellAction";

  const dispatch = createEventDispatcher<{ del: void }>();

  /** REVEAL_W（lib/swipeCell）：展开宽度 = 删除键宽。 */
  const REVEAL_W = 76;
  /** 折叠动画时长 = --md-duration-slow，与 CSS 保持一致。 */
  const REMOVE_ANIMATE_MS = 320;

  let cellEl: HTMLElement;
  let removing = false;

  // 主页滑删（设计稿 §02/§04）：先播「滑出 + 高度折叠」再派发 del，
  // store 在动画结束才移除行；失败时行会随重渲插回（card-in 重播）。
  function handleDel() {
    if (removing) return;
    removing = true;
    if (cellEl) {
      cellEl.style.height = `${cellEl.offsetHeight}px`;
      void cellEl.getBoundingClientRect(); // 强制回流，保证高度过渡生效
      cellEl.classList.add("removing");
    }
    setTimeout(() => dispatch("del"), REMOVE_ANIMATE_MS);
  }
</script>

<!-- del-btn 常驻 DOM 在卡片层下，左滑露出（≤44 最小命中）；手势由 use:swipeCell 驱动 -->
<div class="swipe-cell" bind:this={cellEl} use:swipeCell>
  <button class="del-btn" style={`width:${REVEAL_W}px`} aria-label="删除此胶囊" on:click={handleDel}>
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>
    <span>删除</span>
  </button>
  <div class="swipe-content">
    <slot />
  </div>
</div>

<style>
  .swipe-cell {
    position: relative;
    overflow: hidden;
    border-radius: 0 var(--md-r-card) var(--md-r-card) 0;
    /* 垂直滚动交浏览器（pointercancel 回弹），水平位移归滑删手势 */
    touch-action: pan-y;
  }
  .del-btn {
    position: absolute;
    top: 4px; /* 对齐 CapsuleCard margin: 4px 0 */
    bottom: 4px;
    right: 0;
    border: none;
    cursor: pointer;
    background: var(--md-error);
    color: #fff;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 4px;
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.06em;
    border-radius: 0 var(--md-r-card) var(--md-r-card) 0;
  }
  .del-btn svg { width: 20px; height: 20px; fill: currentColor; }
  .del-btn:active { filter: brightness(0.9); }
  .swipe-content {
    position: relative;
    transform: translateX(var(--dx, 0px)); /* 手势层唯一输出 */
    will-change: transform;
  }
  .swipe-content.snap {
    transition: transform var(--md-duration-medium) var(--md-ease-standard);
  }
  /* 拖拽中禁用卡片按压缩放，避免与 --dx 位移叠加 */
  .swipe-content.is-dragging :global(.capsule-card) { transform: none !important; }
  /* 删除折叠：右滑出屏 + 高度收敛，动画结束后才改 store（设计稿 §3.4） */
  .swipe-cell.removing {
    transition:
      transform var(--md-duration-slow) var(--md-ease-standard),
      opacity var(--md-duration-slow) var(--md-ease-standard),
      height var(--md-duration-slow) var(--md-ease-standard);
    transform: translateX(-100%);
    opacity: 0;
    height: 0 !important;
  }
  @media (prefers-reduced-motion: reduce) {
    .swipe-content.snap,
    .swipe-cell.removing {
      transition: none;
    }
  }
</style>
