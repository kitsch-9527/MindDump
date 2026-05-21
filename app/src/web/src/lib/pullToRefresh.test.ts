import { describe, it, expect } from "vitest";
import {
  calcDisplacement,
  nextState,
  PULL_THRESHOLD,
  MAX_PULL,
} from "./pullToRefresh";

describe("calcDisplacement", () => {
  it("returns 0 when start === current", () => {
    expect(calcDisplacement(100, 100)).toBe(0);
  });

  it("returns positive delta when current > start", () => {
    expect(calcDisplacement(100, 160)).toBe(60);
  });

  it("returns 0 when current < start (upward scroll, not pull)", () => {
    expect(calcDisplacement(100, 80)).toBe(0);
  });
});

describe("nextState", () => {
  it("returns idle when displacement is 0 and not loading", () => {
    expect(nextState(0, false)).toBe("idle");
  });

  it("returns pulling when 0 < displacement < threshold", () => {
    expect(nextState(30, false)).toBe("pulling");
  });

  it("returns threshold when displacement >= threshold", () => {
    expect(nextState(PULL_THRESHOLD, false)).toBe("threshold");
    expect(nextState(PULL_THRESHOLD + 10, false)).toBe("threshold");
  });

  it("returns loading when isLoading is true regardless of displacement", () => {
    expect(nextState(0, true)).toBe("loading");
    expect(nextState(50, true)).toBe("loading");
    expect(nextState(PULL_THRESHOLD, true)).toBe("loading");
  });
});

describe("constants", () => {
  it("PULL_THRESHOLD is 60", () => {
    expect(PULL_THRESHOLD).toBe(60);
  });

  it("MAX_PULL is 80", () => {
    expect(MAX_PULL).toBe(80);
  });
});
