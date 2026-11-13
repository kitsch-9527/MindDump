/**
 * Forces the root element and #app to the viewport height via inline style.
 *
 * This overcomes a Chromium 148+ WebView bug on file:// URIs where
 * `height: 100%` / `100vh` on `<html>` can resolve to 0px (stretch-sizing),
 * collapsing the entire height chain.
 *
 * Fallback cascade:
 *   window.innerHeight  ->  screen.availHeight  ->  480px
 */
export function fixAppHeight(): void {
  const h = Math.max(
    window.innerHeight,
    window.screen?.availHeight || 0,
    480,
  );
  document.documentElement.style.height = h + "px";
  const app = document.getElementById("app");
  if (app) app.style.height = h + "px";
}

/**
 * Call once at app startup.  Runs fixAppHeight immediately and wires
 * up listeners so it re-applies on resize, orientation, or keyboard events.
 */
export function setupHeightFix(): void {
  fixAppHeight();
  window.addEventListener("resize", fixAppHeight);
  window.addEventListener("load", fixAppHeight);
  if (typeof ResizeObserver !== "undefined") {
    const ro = new ResizeObserver(() => fixAppHeight());
    ro.observe(document.documentElement);
  }
}
