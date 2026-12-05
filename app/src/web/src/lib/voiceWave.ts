/**
 * 录音波形条手势判定纯函数（ui/编辑页录音波形条-生成逻辑与交互设计.html §3.2 手势契约）：
 * - 点按 = 抬起 ≤300ms（宽容至 500ms）且位移 <8px 且未触发长按 → 播放/暂停；
 * - 横拖 = 位移 ≥8px 且横向主导 → 扫动 seek（取消长按计时）；纵向 → 让位页面滚动；
 * - 长按 = 按住 ≥500ms 且位移 <8px → 触觉 + 系统打开（抬起不回退、不再触发点按）。
 *
 * 判定收敛在此便于 vitest 锁边界；组件只做事件接线与副作用（RPC/触觉/气泡）。
 */

/** 点按上限（ms）：抬起超过即不再算点按。 */
export const TAP_MAX_MS = 300;
/** 点按宽容（ms）：300–500ms 之间抬起且无位移，仍按点按处理（§3.2 判定轴）。 */
export const TAP_TOLERANCE_MS = 200;
/** 长按门槛（ms）：按住达到即触发系统打开。 */
export const LONG_PRESS_MS = 500;
/** 位移判别阈值（px）：平台 touch slop 常用量级。 */
export const SLOP_PX = 8;

/** 手势相位：down=待判定；scrubbing=已转扫动；cancelled=滚动逃逸/放弃。 */
export type PointerPhase = "down" | "scrubbing" | "cancelled";

export interface GestureState {
  phase: PointerPhase;
  downAt: number;
  startX: number;
  startY: number;
  /** 长按已触发：抬起不回退、不再触发点按（§3.2）。 */
  longFired: boolean;
}

export function gestureDown(x: number, y: number, now: number): GestureState {
  return { phase: "down", downAt: now, startX: x, startY: y, longFired: false };
}

export type MoveVerdict = "none" | "scrub" | "cancel";

/**
 * 移动分类（就地迁移相位）：位移不足 → none（scrubbing 态下保持 scrub）；已扫动 → 继续
 * scrub；横向主导过 slop → 转 scrub（取消长按）；纵向主导过 slop → cancel（滚动逃逸，
 * 竖滑交还页面）。
 */
export function gestureMove(state: GestureState, x: number, y: number): MoveVerdict {
  if (state.phase === "cancelled") return "cancel";
  if (state.phase === "scrubbing") return "scrub";
  const dx = x - state.startX;
  const dy = y - state.startY;
  if (Math.hypot(dx, dy) < SLOP_PX) return "none";
  if (Math.abs(dx) > Math.abs(dy)) {
    state.phase = "scrubbing";
    return "scrub";
  }
  state.phase = "cancelled";
  return "cancel";
}

export type UpVerdict = "tap" | "scrub-commit" | "long-press" | "ignore";

/** 抬起分类：长按已触发 → long-press（消费）；扫动 → 提交 seek；否则按位移时间判点按。 */
export function gestureUp(state: GestureState, now: number): UpVerdict {
  if (state.phase === "cancelled") return "ignore";
  if (state.longFired) return "long-press";
  if (state.phase === "scrubbing") return "scrub-commit";
  const dt = now - state.downAt;
  return dt <= TAP_MAX_MS + TAP_TOLERANCE_MS ? "tap" : "ignore";
}

/** 长按是否到点（组件用它守护 setTimeout 回调；扫动中/已触发均不触发）。 */
export function isLongPressDue(state: GestureState, now: number): boolean {
  return state.phase === "down" && !state.longFired && now - state.downAt >= LONG_PRESS_MS;
}

export function markLongPressFired(state: GestureState): void {
  state.longFired = true;
}

export function markScrubbing(state: GestureState): void {
  state.phase = "scrubbing";
}

export function cancelGesture(state: GestureState): void {
  state.phase = "cancelled";
}
