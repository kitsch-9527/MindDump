/** SPA 全局轻提示（单例节点挂 body；reduced-motion 下即时显示）。
 *  可携带一个动作按钮（主页滑删撤销：设计稿 §01「Toast + 撤销兜底」）：
 *  `toast("已移入回收站", { durationMs: 5000, actionLabel: "撤销", onAction })`。 */
interface ToastOptions {
  durationMs?: number;
  actionLabel?: string;
  onAction?: () => void;
}

let el: HTMLDivElement | null = null;
let timer: ReturnType<typeof setTimeout> | null = null;

function hide(): void {
  if (el) el.style.opacity = "0";
}

export function toast(message: string, opts: number | ToastOptions = 2000): void {
  const o: ToastOptions = typeof opts === "number" ? { durationMs: opts } : opts;
  if (typeof document === "undefined") return;
  if (!el) {
    el = document.createElement("div");
    el.setAttribute("role", "status");
    el.style.cssText =
      "position:fixed;left:50%;bottom:96px;transform:translateX(-50%);z-index:9999;" +
      "background:rgba(20,22,27,.92);color:#fff;font:500 13px/1.4 system-ui,sans-serif;" +
      "border-radius:999px;padding:9px 18px;opacity:0;transition:opacity 240ms;pointer-events:none;" +
      "display:flex;align-items:center;max-width:calc(100vw - 48px);";
    document.body.appendChild(el);
  }
  // 重建内容：文本 + 可选动作按钮（无按钮时保持纯文本，pointer-events 不拦截页面）
  el.textContent = "";
  const text = document.createElement("span");
  text.textContent = message;
  text.style.overflow = "hidden";
  text.style.textOverflow = "ellipsis";
  text.style.whiteSpace = "nowrap";
  el.appendChild(text);
  if (o.actionLabel) {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.textContent = o.actionLabel;
    btn.style.cssText =
      "background:none;border:none;color:#0A84FF;font:700 13px/1.4 system-ui,sans-serif;" +
      "padding:0 0 0 12px;cursor:pointer;flex:none;";
    btn.addEventListener("click", () => {
      hide();
      if (timer) clearTimeout(timer);
      o.onAction?.();
    });
    el.appendChild(btn);
  }
  el.style.pointerEvents = o.actionLabel ? "auto" : "none";
  el.style.opacity = "1";
  if (timer) clearTimeout(timer);
  timer = setTimeout(hide, o.durationMs ?? 2000);
}
