/**
 * 主页滑删（docs/设计/ui/主页-滑动删除-ui设计与逻辑.html §3）：纯判定逻辑。
 * 手势 DOM 层在 swipeCellAction.ts；本文件刻意不碰 DOM，保证可单测。
 *
 * 交互：手指向左滑卡片 → 右侧露出 76px 删除键 → 点击删除（软删进回收站）。
 * 向右滑受橡皮筋阻尼（无左侧动作键），松手按距离/速度吸附展开或收起。
 */

/** 展开宽度 = 删除键宽（44 最小命中 + 图标文字余量）。 */
export const REVEAL_W = 76;
/** 距离判据比例：位移超过展开宽的 32%（≈24px）→ 吸附展开。 */
export const OPEN_RATIO = 0.32;
/** 速度判据：向左轻扫 ≥0.35 px/ms → 距离不足也直接展开。 */
export const FLICK_V = 0.35;
/** 水平/垂直意图锁定阈值：位移超过它才算拖拽（否则视为点击）。 */
export const DRAG_START = 10;
/** 点击抑制阈值：累计位移超过即吞掉本次 click（防滑完误进编辑器）。 */
export const TAP_SLOP = 6;
/** 越界橡皮筋阻尼系数。 */
export const RUBBER = 0.35;
/** 右拉橡皮筋上限（无左键，只允许小幅拖出回弹）。 */
export const RIGHT_PULL_MAX = 24;
/** 左拉越过展开宽的阻尼上限。 */
export const OVER_PULL_MAX = 40;
/** 速度采样窗口：取最新样本前这么多 ms 内的首末样本（VelocityTracker 思路）。 */
export const VELOCITY_WINDOW_MS = 90;
/** 左缘排除区（让给智能侧边栏贴边触发）。 */
export const EDGE_GUARD_LEFT = 24;
/** 右缘排除区（让给系统返回手势）。 */
export const EDGE_GUARD_RIGHT = 28;

/** 展开 / 收起位置（--dx 的吸附目标值）。 */
export const SNAP_OPEN = -REVEAL_W;
export const SNAP_CLOSED = 0;

export interface Sample {
  x: number;
  t: number;
}

/**
 * 吸附判定（§3.3）：base 为按下前的位置，dx 为松手时位移（px，向右为正），
 * vx 为松手速度（px/ms）。返回吸附目标 x 偏移。
 */
export function decideSnap(base: number, dx: number, vx: number): number {
  if (base === SNAP_CLOSED) {
    // 收起态 → 展开判据：① 距离达标；② 快速轻扫
    if (dx <= SNAP_OPEN * OPEN_RATIO) return SNAP_OPEN;
    if (vx <= -FLICK_V && dx <= -DRAG_START) return SNAP_OPEN;
    return SNAP_CLOSED;
  }
  // 展开态 → 收起判据（对称）：① 右向快扫；② 拉回超 32%
  if (vx >= FLICK_V) return SNAP_CLOSED;
  if (dx >= SNAP_OPEN * (1 - OPEN_RATIO)) return SNAP_CLOSED;
  return SNAP_OPEN;
}

/**
 * 跟手位移钳制：右拉走橡皮筋（上限 RIGHT_PULL_MAX），
 * 左拉越过 (SNAP_OPEN - OVER_PULL_MAX) 的部分受阻尼。
 */
export function clampDx(dx: number): number {
  if (dx > 0) return Math.min(dx * RUBBER, RIGHT_PULL_MAX);
  const min = SNAP_OPEN - OVER_PULL_MAX;
  if (dx < min) return min + (dx - min) * RUBBER;
  return dx;
}

/** 松手速度：最新样本前 ~90ms 窗口内首末位移；窗口内无有效样本 → 0。 */
export function velocityOf(samples: Sample[]): number {
  if (samples.length < 2) return 0;
  const last = samples[samples.length - 1];
  let first = samples[0];
  for (const s of samples) {
    if (last.t - s.t <= VELOCITY_WINDOW_MS) {
      first = s;
      break;
    }
  }
  const dt = last.t - first.t;
  return dt > 0 ? (last.x - first.x) / dt : 0;
}

/** 边缘排除区（§3.4）：左缘让给侧边栏贴边手势、右缘让给系统返回手势。 */
export function isInEdgeGuard(localX: number, containerWidth: number): boolean {
  return localX < EDGE_GUARD_LEFT || containerWidth - localX < EDGE_GUARD_RIGHT;
}
