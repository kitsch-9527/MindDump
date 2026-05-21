/**
 * Forces the root element and #app to the viewport height via inline style.
 *
 * This overcomes a Chromium 148+ WebView bug on file:// URIs where
 * `height: 100%` / `100vh` on `<html>` can resolve to 0px (stretch-sizing),
 * collapsing the entire height chain and clipping normal-flow content.
 *
 * Because `overflow: hidden` must be absent from #app (see capsule-types.css),
 * any content that overflows the explicit height remains visible instead of
 * being clipped — FAB excepted since it uses `position: fixed`.
 *
 * Fallback cascade:
 *   window.innerHeight  →  screen.availHeight  →  480px
 */
export function setupHeightFix(): void {
  const h = Math.max(
    window.innerHeight,
    window.screen?.availHeight || 0,
    480,
  );
  const root = document.documentElement;
  root.style.height = `${h}px`;
  const app = document.getElementById("app");
  if (app) app.style.height = `${h}px`;
}
