import { describe, it, expect, beforeEach } from "vitest";
import { fixAppHeight } from "./heightFix";

/**
 * Android WebView (Chromium 148+) file:// bug:
 * `height: 100%` / `100vh` on `<html>` can resolve to 0px (stretch-sizing).
 *
 * The fix uses explicit `height` + no `overflow:hidden` in CSS, so
 * content that overflows the explicit height remains visible.
 * Fallback cascade:
 *   window.innerHeight  →  screen.availHeight  →  480px
 */

describe("fixAppHeight", () => {
  beforeEach(() => {
    document.body.innerHTML = '<div id="app"></div>';
    document.documentElement.style.height = "";
    const app = document.getElementById("app");
    if (app) app.style.height = "";
  });

  it("uses window.innerHeight when available", () => {
    Object.defineProperty(window, "innerHeight", {
      value: 812,
      configurable: true,
    });

    fixAppHeight();

    expect(document.documentElement.style.height).toBe("812px");
    const app = document.getElementById("app");
    expect(app!.style.height).toBe("812px");
  });

  it("falls back to screen.availHeight when innerHeight is 0", () => {
    Object.defineProperty(window, "innerHeight", {
      value: 0,
      configurable: true,
    });
    Object.defineProperty(window, "screen", {
      value: { availHeight: 700 },
      configurable: true,
    });

    fixAppHeight();

    const h = parseInt(document.documentElement.style.height);
    expect(h).toBe(700);
    const app = document.getElementById("app");
    expect(parseInt(app!.style.height)).toBe(700);
  });

  it("falls back to 480 when both innerHeight and screen.availHeight are 0", () => {
    Object.defineProperty(window, "innerHeight", {
      value: 0,
      configurable: true,
    });
    Object.defineProperty(window, "screen", {
      value: { availHeight: 0 },
      configurable: true,
    });

    fixAppHeight();

    const h = parseInt(document.documentElement.style.height);
    expect(h).toBe(480);
    const app = document.getElementById("app");
    expect(parseInt(app!.style.height)).toBe(480);
  });

  it("always sets height on both html and #app (never empty)", () => {
    fixAppHeight();

    expect(document.documentElement.style.height).toBeTruthy();
    const app = document.getElementById("app");
    expect(app!.style.height).toBeTruthy();
  });
});
