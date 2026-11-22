/**
 * 滑删手势层（docs/设计/ui/主页-滑动删除-ui设计与逻辑.html §3）：
 * `use:swipeCell` 挂在 `.swipe-cell` 根元素上，驱动其直接子元素 `.swipe-content`
 * 的 `--dx` 位移；`.del-btn` 的点击由组件层接线，本 action 只管手势。
 *
 * - 判定逻辑全部来自 lib/swipeCell 纯函数（可单测），这里只做 DOM 编排。
 * - 全局同时只允许一行展开（互斥）；滚动 / 点击空白 / 按下其他行 → 收起。
 * - `touch-action: pan-y`（组件 CSS）把垂直滚动交给浏览器：浏览器接管滚动时
 *   派发 pointercancel，本层回弹到按下前位置，不抢滚动。
 */
import type { Action } from "svelte/action";
import {
  clampDx,
  decideSnap,
  DRAG_START,
  isInEdgeGuard,
  SNAP_CLOSED,
  SNAP_OPEN,
  TAP_SLOP,
  velocityOf,
  type Sample,
} from "./swipeCell";

export interface SwipeCellParams {
  /** 置 true 时禁用滑动（保留删除按钮占位，例如窄屏禁用场景）。 */
  disabled?: boolean;
}

interface Gesture {
  pid: number;
  cell: HTMLElement;
  content: HTMLElement;
  x0: number;
  y0: number;
  /** 按下前的吸附位置（0 收起 / -76 展开）。 */
  base: number;
  dx: number;
  moved: boolean;
  locked: null | "h" | "v";
  samples: Sample[];
}

interface OpenEntry {
  cell: HTMLElement;
  content: HTMLElement;
}

// ── 模块级状态：全局唯一手势 + 全局唯一展开行 ────────────────────────────────
let gesture: Gesture | null = null;
let openCell: OpenEntry | null = null;
/**
 * 滑动结束时刻（仅记录 moved 的手势）。真实触摸下大位移拖拽 Chromium 不派发
 * click，「只吞下一次 click」的一次性标志会滞留并误吃后续合法点击（实测实体机
 * 删除键第一次点击失效）；改为时间窗：仅吞拖拽结束后 ≤CLICK_SUPPRESS_MS 内的
 * click（小位移拖拽的 click 在此窗口内到达），之后自然过期。
 */
let lastMovedGestureEndAt = 0;
const CLICK_SUPPRESS_MS = 200;
let instances = 0;

function setDx(content: HTMLElement, dx: number, snap: boolean): void {
  content.classList.toggle("snap", snap);
  content.style.setProperty("--dx", `${dx}px`);
}

function hapticTick(): void {
  try {
    navigator.vibrate?.(8);
  } catch {
    /* WebView 无震动权限时静默 */
  }
}

function closeOpenCell(): void {
  if (!openCell) return;
  setDx(openCell.content, SNAP_CLOSED, true);
  openCell = null;
}

function contentOf(cell: HTMLElement): HTMLElement | null {
  return cell.querySelector<HTMLElement>(":scope > .swipe-content");
}

/** 向上找最近的纵向滚动容器（list-container），用于「滚动 → 收起」。 */
function findScrollParent(el: HTMLElement): HTMLElement | null {
  let p = el.parentElement;
  while (p) {
    const oy = getComputedStyle(p).overflowY;
    if (oy === "auto" || oy === "scroll") return p;
    p = p.parentElement;
  }
  return null;
}

function onDocPointerDown(e: PointerEvent): void {
  // 按在展开行之外（含 del-btn，那由删除链路自己收）→ 收起
  if (openCell && !openCell.cell.contains(e.target as Node)) closeOpenCell();
}

/** Svelte action：见文件头。 */
export const swipeCell: Action<HTMLElement, SwipeCellParams | undefined> = (node, params) => {
  let disabled = params?.disabled ?? false;

  const content = contentOf(node);
  const scrollParent = findScrollParent(node);

  function onPointerDown(e: PointerEvent) {
    if (gesture || disabled) return; // 多指：只认第一根
    const target = e.target as Element | null;
    if (!target || !content) return;
    if (target.closest(".del-btn")) return; // 删除键按下不启动滑动
    if (!target.closest(".swipe-content")) return;
    const rect = node.getBoundingClientRect();
    const localX = e.clientX - rect.left;
    if (isInEdgeGuard(localX, document.documentElement.clientWidth)) return; // 左右缘手势排除区

    const base = openCell?.cell === node ? SNAP_OPEN : SNAP_CLOSED;
    if (openCell && openCell.cell !== node) closeOpenCell(); // 互斥：旧行立即收起
    gesture = {
      pid: e.pointerId,
      cell: node,
      content,
      x0: e.clientX,
      y0: e.clientY,
      base,
      dx: base,
      moved: false,
      locked: null,
      samples: [],
    };
    content.classList.remove("snap");
    try {
      content.setPointerCapture(e.pointerId);
    } catch {
      /* 指针可能已释放 */
    }
  }

  function onPointerMove(e: PointerEvent) {
    if (!gesture || e.pointerId !== gesture.pid) return;
    const g = gesture;
    const dxTot = Math.abs(e.clientX - g.x0);
    const dyTot = Math.abs(e.clientY - g.y0);
    if (!g.locked && (dxTot > DRAG_START || dyTot > DRAG_START)) {
      g.locked = dxTot > dyTot ? "h" : "v";
    }
    if (g.locked !== "h") return; // 垂直意图 → 让给滚动（pointercancel 收尾）
    g.dx = clampDx(g.base + (e.clientX - g.x0));
    if (!g.moved && Math.hypot(dxTot, dyTot) > TAP_SLOP) g.moved = true;
    if (g.moved) g.content.classList.add("is-dragging");
    g.samples.push({ x: e.clientX, t: performance.now() });
    if (g.samples.length > 8) g.samples.shift();
    setDx(g.content, g.dx, false);
  }

  function endGesture(e: PointerEvent, cancelled: boolean) {
    if (!gesture || e.pointerId !== gesture.pid) return;
    const g = gesture;
    g.content.classList.remove("is-dragging");
    if (cancelled) {
      // 滚动接管 → 回弹到按下前位置
      setDx(g.content, g.base, true);
      if (g.base === SNAP_CLOSED && openCell?.cell === node) openCell = null;
      if (g.moved) lastMovedGestureEndAt = performance.now();
      gesture = null;
      return;
    }
    const vx = velocityOf(g.samples);
    const target = decideSnap(g.base, g.dx, vx);
    setDx(g.content, target, true);
    if (target === SNAP_OPEN && openCell?.cell !== node) {
      openCell = { cell: node, content: g.content };
      hapticTick();
    } else if (target === SNAP_CLOSED && openCell?.cell === node) {
      openCell = null;
    }
    if (g.moved) lastMovedGestureEndAt = performance.now(); // 滑过就不算点击（时间窗）
    gesture = null;
  }

  function onClickCapture(e: MouseEvent) {
    const target = e.target as Element | null;
    if (!target) return;
    if (performance.now() - lastMovedGestureEndAt < CLICK_SUPPRESS_MS) {
      // 刚结束的拖拽尾随 click（小位移时 Chromium 会补发）：吞掉，防误触卡片
      e.preventDefault();
      e.stopPropagation();
      return;
    }
    // 展开行上点内容 → 只收起不进编辑器（置顶键放行其自身行为）
    if (openCell?.cell === node && target.closest(".swipe-content")) {
      if (!target.closest(".pin-btn")) e.stopPropagation();
      closeOpenCell();
    }
  }

  function onScrollParentScroll() {
    if (openCell?.cell === node && !gesture) closeOpenCell();
  }

  node.addEventListener("pointerdown", onPointerDown);
  node.addEventListener("pointermove", onPointerMove);
  node.addEventListener("pointerup", endGesture);
  node.addEventListener("pointercancel", endGesture);
  node.addEventListener("click", onClickCapture, true); // capture：先于卡片 open 分发
  scrollParent?.addEventListener("scroll", onScrollParentScroll, { passive: true });
  if (instances++ === 0) document.addEventListener("pointerdown", onDocPointerDown, true);

  return {
    update(p) {
      disabled = p?.disabled ?? false;
    },
    destroy() {
      node.removeEventListener("pointerdown", onPointerDown);
      node.removeEventListener("pointermove", onPointerMove);
      node.removeEventListener("pointerup", endGesture);
      node.removeEventListener("pointercancel", endGesture);
      node.removeEventListener("click", onClickCapture, true);
      scrollParent?.removeEventListener("scroll", onScrollParentScroll);
      if (--instances === 0) document.removeEventListener("pointerdown", onDocPointerDown, true);
      if (gesture?.cell === node) gesture = null;
      if (openCell?.cell === node) openCell = null; // 行被删（软删/撤销重渲）时不残留
    },
  };
};
