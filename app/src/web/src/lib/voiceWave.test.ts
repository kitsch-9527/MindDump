import { describe, expect, it } from "vitest";
import {
  LONG_PRESS_MS,
  SLOP_PX,
  TAP_MAX_MS,
  cancelGesture,
  gestureDown,
  gestureMove,
  gestureUp,
  isLongPressDue,
  markLongPressFired,
  markScrubbing,
} from "./voiceWave";

/** 快捷构造：按下后返回 state。 */
function down(x = 100, y = 100, t = 1_000) {
  return gestureDown(x, y, t);
}

describe("voiceWave 手势判定（§3.2 手势契约）", () => {
  it("位移不足时不做判定", () => {
    const s = down(100, 100);
    expect(gestureMove(s, 100 + SLOP_PX - 1, 100)).toBe("none");
    expect(gestureMove(s, 100, 100 + SLOP_PX - 1)).toBe("none");
  });

  it("横向主导过 slop → 转 scrub；纵向主导 → cancel（滚动逃逸）", () => {
    const h = down(100, 100);
    expect(gestureMove(h, 100 + SLOP_PX + 1, 100 + 2)).toBe("scrub");
    expect(h.phase).toBe("scrubbing");

    const v = down(100, 100);
    expect(gestureMove(v, 100 + 2, 100 + SLOP_PX + 1)).toBe("cancel");
    expect(v.phase).toBe("cancelled");
  });

  it("进入 scrub 后任意方向位移都继续 scrub", () => {
    const s = down(100, 100);
    markScrubbing(s);
    expect(gestureMove(s, 100, 100 - 30)).toBe("scrub");
  });

  it("cancelled 后移动与抬起均忽略", () => {
    const s = down();
    cancelGesture(s);
    expect(gestureMove(s, 200, 200)).toBe("cancel");
    expect(gestureUp(s, 2_000)).toBe("ignore");
  });

  it("抬起时限：tap 上限 + 宽容带", () => {
    const fast = down(100, 100, 1_000);
    expect(gestureUp(fast, 1_000 + TAP_MAX_MS)).toBe("tap");
    const tolerant = down(100, 100, 1_000);
    expect(gestureUp(tolerant, 1_000 + TAP_MAX_MS + 200)).toBe("tap"); // 300–500ms 宽容
    const late = down(100, 100, 1_000);
    expect(gestureUp(late, 1_000 + TAP_MAX_MS + 200 + 1)).toBe("ignore");
  });

  it("扫动抬起 → 提交 seek", () => {
    const s = down(100, 100, 1_000);
    markScrubbing(s);
    expect(gestureUp(s, 1_000 + 1_500)).toBe("scrub-commit");
  });

  it("长按触发后抬起 → long-press（消费，不回退成点按）", () => {
    const s = down(100, 100, 1_000);
    markLongPressFired(s);
    expect(gestureUp(s, 1_000 + 700)).toBe("long-press");
  });

  it("isLongPressDue：仅 down 态、未触发、达门槛时为真", () => {
    const s = down(100, 100, 1_000);
    expect(isLongPressDue(s, 1_000 + LONG_PRESS_MS - 1)).toBe(false);
    expect(isLongPressDue(s, 1_000 + LONG_PRESS_MS)).toBe(true);
    markLongPressFired(s);
    expect(isLongPressDue(s, 1_000 + LONG_PRESS_MS + 100)).toBe(false);

    const scrubbed = down(100, 100, 1_000);
    markScrubbing(scrubbed);
    expect(isLongPressDue(scrubbed, 1_000 + LONG_PRESS_MS + 100)).toBe(false);
  });

  it("长按与扫动互斥：先转扫动则长按不再到点", () => {
    const s = down(100, 100, 1_000);
    expect(gestureMove(s, 100 + SLOP_PX + 5, 100)).toBe("scrub");
    expect(isLongPressDue(s, 1_000 + LONG_PRESS_MS + 50)).toBe(false);
  });
});
