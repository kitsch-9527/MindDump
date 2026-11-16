/** SPA 全局轻提示（单例节点挂 body；reduced-motion 下即时显示）。 */
let el: HTMLDivElement | null = null;
let timer: ReturnType<typeof setTimeout> | null = null;

export function toast(message: string, durationMs = 2000): void {
  if (typeof document === "undefined") return;
  if (!el) {
    el = document.createElement("div");
    el.setAttribute("role", "status");
    el.style.cssText =
      "position:fixed;left:50%;bottom:96px;transform:translateX(-50%);z-index:9999;" +
      "background:rgba(20,22,27,.92);color:#fff;font:500 13px/1.4 system-ui,sans-serif;" +
      "border-radius:999px;padding:9px 18px;opacity:0;transition:opacity 240ms;pointer-events:none;";
    document.body.appendChild(el);
  }
  el.textContent = message;
  el.style.opacity = "1";
  if (timer) clearTimeout(timer);
  timer = setTimeout(() => {
    if (el) el.style.opacity = "0";
  }, durationMs);
}
