import "./styles/capsule-types.css";
import { setupHeightFix } from "./heightFix";

// Android WebView file:// bug: height: 100% / 100vh on html resolves to
// 0px in Chromium 147+. Force explicit pixel heights immediately.
setupHeightFix();

import Home from "./routes/Home.svelte";
import Editor from "./routes/Editor.svelte";
import Capture from "./routes/Capture.svelte";
import Settings from "./routes/Settings.svelte";
import Trash from "./routes/Trash.svelte";
import { Native } from "./bridge/native";
import { routeState, navigate, parseHash } from "./stores/routeStore";

// 防御：任何历史产物把 Svelte internal 的 fs() 泄漏为 window.fs，会撞
// Vditor/Lute（GopherJS）的 Node 环境探测（fs.constants → syscall/js 报错）。
if (typeof (window as any).fs === "function" && !(window as any).fs?.constants) {
  try {
    delete (window as any).fs;
  } catch {
    /* 非 configurable 时忽略（module 隔离下不应发生） */
  }
}
import { mergeDataChanged } from "./stores/capsuleStore";
import type { RouteState } from "./stores/routeStore";

/**
 * β1 SPA 保活路由（17 号 R-08 / 10 号 P0）：
 * - Home 常驻挂载（display 切换，滚动位置保留，返回不重拉）；
 * - Editor / Capture / Trash / Settings 首次进入按需挂载，之后保留；
 * - `trigger` 监听上移到 main.ts：任意页面触发都能跳转 Capture（R-08 握手前由
 *   Native 缓存、握手后重放）。
 */

const ROUTE_CLASS = "route-page";
const HIDDEN_CLASS = "route-page--hidden";

function createPageContainer(id: string): HTMLElement {
  let el = document.getElementById(id);
  if (el) return el;
  el = document.createElement("div");
  el.id = id;
  el.className = `${ROUTE_CLASS} ${HIDDEN_CLASS}`;
  document.getElementById("app")!.appendChild(el);
  return el;
}

const pageEls: Record<string, HTMLElement> = {
  home: createPageContainer("page-home"),
  editor: createPageContainer("page-editor"),
  capture: createPageContainer("page-capture"),
  settings: createPageContainer("page-settings"),
  trash: createPageContainer("page-trash"),
};

const mounted: Record<string, boolean> = {
  home: true, // Home 常驻
  editor: false,
  capture: false,
  settings: false,
  trash: false,
};

new Home({ target: pageEls.home });

function ensureMounted(name: string) {
  if (mounted[name]) return;
  if (name === "editor") new Editor({ target: pageEls.editor });
  else if (name === "capture") new Capture({ target: pageEls.capture });
  else if (name === "settings") new Settings({ target: pageEls.settings });
  else if (name === "trash") new Trash({ target: pageEls.trash });
  mounted[name] = true;
}

function showPage(name: string) {
  for (const key of Object.keys(pageEls)) {
    const hidden = key !== name;
    pageEls[key].classList.toggle(HIDDEN_CLASS, hidden);
  }
}

function routeToPage(state: RouteState): string {
  if (state.route === "/home" || state.route === "/" || state.route === "") return "home";
  if (state.route === "/settings") return "settings";
  if (state.route === "/trash") return "trash";
  if (state.route.startsWith("/editor")) return "editor";
  if (state.route === "/capture") return "capture";
  return "home";
}

function applyRoute() {
  const state = parseHash();
  const page = routeToPage(state);
  ensureMounted(page);
  showPage(page);
  routeState.set(state);
}

// trigger 上移（β1）：任意页面收到触发事件 → 跳 Capture（R-04 停旧起新由原生仲裁）
Native.on("trigger", (payload: any) => {
  const source = payload?.source || "unknown";
  const traceId = payload?.traceId || crypto.randomUUID();
  navigate(`#/capture?source=${encodeURIComponent(source)}&traceId=${encodeURIComponent(traceId)}`);
});

// dataChanged 增量 merge（α4）：store 内部按 capsuleIds/dates 失效，各页按需拉取
Native.on("dataChanged", (payload: any) => {
  mergeDataChanged(payload || {});
});

Native.on("mediaPicked", (payload: any) => {
  // 由 Editor/Capture 页内订阅处详处理；此处仅日志兜底
  console.log("[MindDump] mediaPicked", payload);
});

window.addEventListener("hashchange", applyRoute);
applyRoute();

// R-08 握手：bundle 就绪后通知 Native 重放缓冲事件
Native.handshake();
