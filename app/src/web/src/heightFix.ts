/**
 * Forces the root element and #app to the viewport height via inline style.
 *
 * This overcomes a Chromium 148+ WebView bug on file:// URIs where
 * `height: 100%` / `100vh` on `<html>` can resolve to 0px (stretch-sizing),
 * collapsing the entire height chain.
 *
 * Fallback cascade:
 *   window.innerHeight  ->  screen.availHeight  ->  480px
 *
 * 悬浮宿主例外（CaptureHostActivity，hash 带 host=1）：WebView 视口 = 悬浮卡片高度，
 * 而 screen.availHeight 是全屏值——参与 max 会把根元素撑到比卡片高，
 * 操作行（保存/切语音）被裁出卡片外，因此宿主内只信视口高度。
 */
export function fixAppHeight(): void {
  const inHostCard = (() => {
    const query = location.hash.split("?")[1] ?? "";
    try {
      return new URLSearchParams(query).get("host") === "1";
    } catch {
      return false;
    }
  })();
  const h = inHostCard
    ? // 宿主卡片视口是多少文档就是多少——任何额外下限（如 480px 兜底）都会把
      // 操作行顶出小卡片/折叠态视口外（CDP 实测：382px 视口被撑到 480px）。
      window.innerHeight
    : Math.max(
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
