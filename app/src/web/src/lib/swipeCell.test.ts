import { describe, expect, it } from "vitest";
import {
  clampDx,
  decideSnap,
  isInEdgeGuard,
  OVER_PULL_MAX,
  REVEAL_W,
  RIGHT_PULL_MAX,
  SNAP_CLOSED,
  SNAP_OPEN,
  velocityOf,
  type Sample,
} from "./swipeCell";

describe("decideSnap 收起态 → 展开判据", () => {
  it("距离判据：位移超过展开宽 32%（≈24.32px）吸附展开", () => {
    expect(decideSnap(SNAP_CLOSED, -25, 0)).toBe(SNAP_OPEN);
    expect(decideSnap(SNAP_CLOSED, -REVEAL_W / 2, 0)).toBe(SNAP_OPEN);
  });

  it("距离不足回弹收起", () => {
    expect(decideSnap(SNAP_CLOSED, -24, 0)).toBe(SNAP_CLOSED);
    expect(decideSnap(SNAP_CLOSED, -1, 0)).toBe(SNAP_CLOSED);
    expect(decideSnap(SNAP_CLOSED, 0, 0)).toBe(SNAP_CLOSED);
  });

  it("速度判据：快扫距离不足也展开（仍需越过意图阈值）", () => {
    expect(decideSnap(SNAP_CLOSED, -12, -0.5)).toBe(SNAP_OPEN);
    // 刚过意图阈值边界
    expect(decideSnap(SNAP_CLOSED, -10, -0.35)).toBe(SNAP_OPEN);
    // 慢速小位移不展开
    expect(decideSnap(SNAP_CLOSED, -8, -0.9)).toBe(SNAP_CLOSED);
    // 快扫但位移未过意图阈值（视为点击）
    expect(decideSnap(SNAP_CLOSED, -6, -2)).toBe(SNAP_CLOSED);
  });

  it("向右拖动一律回弹（无左侧动作键）", () => {
    expect(decideSnap(SNAP_CLOSED, 8, 0.2)).toBe(SNAP_CLOSED);
    expect(decideSnap(SNAP_CLOSED, RIGHT_PULL_MAX, 3)).toBe(SNAP_CLOSED);
  });
});

describe("decideSnap 展开态 → 收起判据", () => {
  it("右向快扫直接收起", () => {
    expect(decideSnap(SNAP_OPEN, SNAP_OPEN + 8, 0.5)).toBe(SNAP_CLOSED);
    expect(decideSnap(SNAP_OPEN, SNAP_OPEN, 0.35)).toBe(SNAP_CLOSED);
  });

  it("拉回超过展开宽 32% 收起", () => {
    // 阈值 -76 * 0.68 = -51.68：拉回超过 ≈24px 即收起（避开浮点边界取 +1px）
    expect(decideSnap(SNAP_OPEN, SNAP_OPEN + REVEAL_W * 0.32 + 1, 0)).toBe(SNAP_CLOSED);
    expect(decideSnap(SNAP_OPEN, 0, 0)).toBe(SNAP_CLOSED);
  });

  it("小幅扰动保持展开", () => {
    expect(decideSnap(SNAP_OPEN, SNAP_OPEN + 8, 0)).toBe(SNAP_OPEN);
    expect(decideSnap(SNAP_OPEN, SNAP_OPEN, 0)).toBe(SNAP_OPEN);
    expect(decideSnap(SNAP_OPEN, SNAP_OPEN - 20, -2)).toBe(SNAP_OPEN);
  });
});

describe("clampDx 跟手钳制", () => {
  it("区间内 1:1 跟手", () => {
    expect(clampDx(-30)).toBe(-30);
    expect(clampDx(SNAP_OPEN)).toBe(SNAP_OPEN);
    expect(clampDx(0)).toBe(0);
  });

  it("右拉橡皮筋：阻尼且封顶", () => {
    expect(clampDx(10)).toBeCloseTo(3.5, 10);
    expect(clampDx(1000)).toBeCloseTo(RIGHT_PULL_MAX, 10);
  });

  it("左拉越界阻尼：输出始终小于输入位移的绝对值（次线性，越拉越重）", () => {
    const min = SNAP_OPEN - OVER_PULL_MAX;
    expect(clampDx(-200)).toBeCloseTo(min + (-200 - min) * 0.35, 10);
    // 橡皮筋不发散：拖 10000px 输出远小于 10000px
    expect(clampDx(-10000)).toBeGreaterThan(-10000);
    expect(clampDx(-10000)).toBeLessThan(-116);
  });
});

describe("velocityOf 速度窗口", () => {
  const ms = (t: number) => t; // 采样时间直接用 ms 数

  it("样本不足返回 0", () => {
    expect(velocityOf([{ x: 0, t: 0 }])).toBe(0);
    expect(velocityOf([])).toBe(0);
  });

  it("窗口内首末样本求速度（向左为负）", () => {
    const samples: Sample[] = [
      { x: 0, t: ms(0) },
      { x: -30, t: ms(40) },
      { x: -60, t: ms(80) },
    ];
    expect(velocityOf(samples)).toBeCloseTo(-60 / 80, 10);
  });

  it("只取最新样本前 90ms 窗口，忽略更早的慢速段", () => {
    const samples: Sample[] = [
      { x: -10, t: ms(0) }, // 窗口外（latest.t - t = 160 > 90）
      { x: -30, t: ms(50) },
      { x: -120, t: ms(140) }, // latest，窗口从 t=50 起算
    ];
    // (−120 − (−30)) / (140 − 50) = −1 px/ms
    expect(velocityOf(samples)).toBeCloseTo(-1, 10);
  });

  it("时间戳相同（dt=0）返回 0，不产生 Infinity", () => {
    const samples: Sample[] = [
      { x: 0, t: 100 },
      { x: -50, t: 100 },
    ];
    expect(velocityOf(samples)).toBe(0);
  });
});

describe("isInEdgeGuard 边缘排除区", () => {
  const W = 390;
  it("左缘 24px / 右缘 28px 内命中", () => {
    expect(isInEdgeGuard(0, W)).toBe(true);
    expect(isInEdgeGuard(23, W)).toBe(true);
    expect(isInEdgeGuard(W - 1, W)).toBe(true);
    expect(isInEdgeGuard(W - 27, W)).toBe(true);
  });

  it("排除区外不命中", () => {
    expect(isInEdgeGuard(24, W)).toBe(false);
    expect(isInEdgeGuard(200, W)).toBe(false);
    expect(isInEdgeGuard(W - 28, W)).toBe(false);
  });
});
