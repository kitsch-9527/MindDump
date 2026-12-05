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
import DebugEditor from "./routes/DebugEditor.svelte";
import MediaSheet from "./components/MediaSheet.svelte";
import { closeMediaSheet } from "./stores/mediaSheetStore";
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
import { lastVoiceFinal } from "./stores/voiceCaptureStore";
import type { RouteState } from "./stores/routeStore";
import { bootstrapAppearance } from "./lib/appearance";
import { initializePermissionCenter } from "./stores/permissionStore";

/**
 * β1 SPA 保活路由（17 号 R-08 / 10 号 P0）：
 * - Home 首次进入挂载，之后常驻（display 切换，滚动位置保留，返回不重拉）；
 *   挂载点在 ensureMounted——悬浮宿主（CaptureHostActivity）直达 #/capture 时
 *   完全跳过 Home 渲染与首屏数据拉取，缩短录音 UI 上屏时间。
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
  debugEditor: createPageContainer("page-debug-editor"),
};

const mounted: Record<string, boolean> = {
  home: false, // 延迟挂载（首次导航到 home 时）；宿主卡直达 #/capture 时跳过 Home 首屏成本
  editor: false,
  capture: false,
  settings: false,
  trash: false,
  debugEditor: false,
};

// 全局图片列表弹层（图片浏览：body 级，避免卡片层级/裁剪问题）
const mediaSheetEl = document.createElement("div");
mediaSheetEl.id = "media-sheet-root";
document.getElementById("app")!.appendChild(mediaSheetEl);
new MediaSheet({ target: mediaSheetEl });

/**
 * 返回键兜底（原生 BackHandler 优先调用）：
 * 先关浮层（图片查看器/图片列表/确认弹层），再交给 hash 路由，最后才退出应用。
 * 返回 "overlay" | "back" | null；null 表示未处理（原生继续走 hash 逻辑）。
 */
declare global {
  interface Window {
    __mdHandleBack?: () => string | null;
  }
}
window.__mdHandleBack = (): string | null => {
  // 1) PhotoSwipe 全屏查看器
  if (document.querySelector(".pswp")) {
    const closeBtn = document.querySelector<HTMLElement>(".pswp__button--close");
    if (closeBtn) closeBtn.click();
    else document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", keyCode: 27, bubbles: true } as KeyboardEventInit));
    return "overlay";
  }
  // 2) 全局图片列表弹层
  if (document.querySelector(".media-mask")) {
    closeMediaSheet();
    return "overlay";
  }
  // 3) 页内确认/选择弹层（删除确认、插图方式）
  const closers = [
    "#page-editor .attach-cancel",
    "#page-capture .attach-cancel",
    "#page-editor .confirm-card .action-btn",
    "#page-trash .confirm-card .action-btn",
  ];
  for (const sel of closers) {
    const el = document.querySelector<HTMLElement>(sel);
    if (el) {
      el.click();
      return "overlay";
    }
  }
  return null;
};
function ensureMounted(name: string) {
  if (mounted[name]) return;
  if (name === "home") new Home({ target: pageEls.home });
  else if (name === "editor") new Editor({ target: pageEls.editor });
  else if (name === "capture") new Capture({ target: pageEls.capture });
  else if (name === "settings") new Settings({ target: pageEls.settings });
  else if (name === "trash") new Trash({ target: pageEls.trash });
  else if (name === "debugEditor") new DebugEditor({ target: pageEls.debugEditor });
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
  // 09 号《设置分类导航改造计划》：#/settings 与子路由 #/settings/* 同归 settings 保活容器
  if (state.route === "/settings" || state.route.startsWith("/settings/")) return "settings";
  if (state.route === "/trash") return "trash";
  if (state.route === "/debug/editor") return "debugEditor";
  if (state.route.startsWith("/editor")) return "editor";
  if (state.route === "/capture") return "capture";
  return "home";
}

// 分阶段显示：HTML 内联骨架（Stage-B）在 SPA 首帧上屏后移除（Stage-C 接管）。
let bootSkeletonRemoved = false;
function removeBootSkeleton() {
  if (bootSkeletonRemoved) return;
  bootSkeletonRemoved = true;
  // 下一帧移除：确保本帧 SPA DOM 已插入并完成首次布局，无空窗闪白
  requestAnimationFrame(() => document.getElementById("boot-skeleton")?.remove());
}

function applyRoute() {
  const state = parseHash();
  const page = routeToPage(state);
  ensureMounted(page);
  showPage(page);
  routeState.set(state);
  removeBootSkeleton();
}

// trigger 上移（β1）：任意页面收到触发事件 → 跳 Capture（R-04 停旧起新由原生仲裁）
Native.on("trigger", (payload: any) => {
  const source = payload?.source || "unknown";
  const traceId = payload?.traceId || crypto.randomUUID();
  const mode = payload?.mode || "keyboard";
  // host=1：由悬浮宿主（CaptureHostActivity）承载 → 保存/返回时请求关窗而非回 Home
  const hostSuffix = payload?.host ? "&host=1" : "";
  console.log(`[MindDump][perf] trigger_received source=${source} traceId=${traceId} mode=${mode}`);
  navigate(
    `#/capture?source=${encodeURIComponent(source)}&traceId=${encodeURIComponent(traceId)}&mode=${encodeURIComponent(mode)}${hostSuffix}`,
  );
});

// 原生悬浮面板的应用内跳转（回收站/中转站等）；Native 在握手前缓存、握手后重放。
Native.on("openRoute", (payload: any) => {
  const hash = String(payload?.hash || "").trim();
  if (hash) navigate(hash);
});

// dataChanged 增量 merge（α4）：store 内部按 capsuleIds/dates 失效，各页按需拉取
Native.on("dataChanged", (payload: any) => {
  mergeDataChanged(payload || {});
});

Native.on("mediaPicked", (payload: any) => {
  // 由 Editor/Capture 页内订阅处详处理；此处仅日志兜底
  console.log("[MindDump] mediaPicked", payload);
});

// 音量键语音可能在 Capture 挂载前结束：先入全局 store，页面挂载后消费。
Native.on("voiceFinal", (payload: any) => {
  lastVoiceFinal.set({
    text: String(payload?.text || ""),
    traceId: payload?.traceId ?? null,
    createdAt: Date.now(),
  });
});

window.addEventListener("hashchange", applyRoute);
applyRoute();

// 外观（主题/玻璃透明度）冷启动即应用：避免重启后要先进设置页才生效
void bootstrapAppearance();

// 权限中心（08 号 §4 / 06 号计划 B1）：冷启动只读检查，appResume 后刷新
initializePermissionCenter();

// R-08 握手：bundle 就绪后通知 Native 重放缓冲事件
Native.handshake();
