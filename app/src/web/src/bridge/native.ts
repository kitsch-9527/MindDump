/**
 * Bridge v2 客户端（17 号 M12 / 03 号 §8 目标契约）。
 *
 * - 单一异步 RPC：`rpc(method, params)` 返回 Promise，Native 通过
 *   `window.__mdBridgeResult(id, json)` 回填；全程不阻塞 JS 线程。
 * - `webReady` 握手（R-08）：bundle 加载完成后调用；Native 缓存的
 *   `trigger` / `dataChanged` 事件随后按序重放到事件订阅器。
 * - 事件：`window.__mdEvent(event, payloadJson)` 由 Native 侧 evaluate 注入，
 *   分发给 `Native.on(event, cb)` 订阅者。
 * - 旧 17 个同步方法保留为兼容层（`legacy`），SPA 各页逐个迁移到 v2。
 */

type EventCallback = (payload: any) => void;

interface RpcRequest {
  id: number;
  method: string;
  params: Record<string, unknown>;
}

interface PendingCall {
  resolve: (value: any) => void;
  reject: (reason: any) => void;
}

const listeners: Map<string, EventCallback[]> = new Map();
const pendingCalls: Map<number, PendingCall> = new Map();
let nextCallId = 1;
let handshakeStarted = false;
let handshakeDone = false;
let mediaPickRequestSeq = 0;

/** 生成一次媒体选择请求 id；保活路由下用它把 mediaPicked 归属到发起页。 */
export function newMediaPickRequestId(): string {
  mediaPickRequestSeq += 1;
  return `pick_${Date.now()}_${mediaPickRequestSeq}`;
}

// ── Native 注入的全局回调 ────────────────────────────────────────────────────────

declare global {
  interface Window {
    __mdBridge?: any;
    __mdBridgeResult?: (id: number, json: string) => void;
    __mdEvent?: (event: string, payloadJson: string) => void;
  }
}

function getBridge(): any | null {
  if (typeof window !== "undefined" && window.__mdBridge) {
    return window.__mdBridge;
  }
  return null;
}

/** Native → JS 结果回填（MindDumpWebView.evaluateJavascript 注入）。 */
window.__mdBridgeResult = (id: number, json: string) => {
  const call = pendingCalls.get(id);
  if (!call) return;
  pendingCalls.delete(id);
  let parsed: any;
  try {
    parsed = typeof json === "string" ? JSON.parse(json) : json;
  } catch {
    parsed = { ok: false, error: "invalid_bridge_json" };
  }
  if (parsed && parsed.ok === true) {
    call.resolve(parsed.result);
  } else {
    call.reject(new Error(String(parsed?.error || "bridge_error")));
  }
};

/** Native → JS 事件（trigger / dataChanged / voice* / mediaPicked）。 */
window.__mdEvent = (event: string, payloadJson: string) => {
  let payload: any = {};
  try {
    payload = typeof payloadJson === "string" ? JSON.parse(payloadJson) : payloadJson;
  } catch {
    payload = {};
  }
  const arr = listeners.get(event);
  if (arr) arr.forEach((cb) => cb(payload));
};

// ── v2 RPC ─────────────────────────────────────────────────────────────────────

function rpc<T = any>(method: string, params: Record<string, unknown> = {}): Promise<T> {
  const bridge = getBridge();
  if (!bridge || typeof bridge.rpc !== "function") {
    return Promise.reject(new Error("JSBridge rpc not available"));
  }
  return new Promise<T>((resolve, reject) => {
    const id = nextCallId++;
    pendingCalls.set(id, { resolve, reject });
    const request: RpcRequest = { id, method, params };
    try {
      bridge.rpc(JSON.stringify(request));
    } catch (e) {
      pendingCalls.delete(id);
      reject(e);
    }
  });
}

export const Native = {
  /** 桥是否就绪（同步探测，兼容层用）。 */
  ready(): boolean {
    return getBridge() !== null;
  },

  /** R-08 握手：SPA 初始化完成后调用一次；触发 Native 重放缓冲事件。 */
  handshake(): void {
    if (handshakeStarted) return;
    handshakeStarted = true;
    if (!getBridge()) {
      // 无桥环境（浏览器开发）：直接视为完成，避免页面永远等待。
      handshakeDone = true;
      return;
    }
    rpc("webReady")
      .then(() => {
        handshakeDone = true;
      })
      .catch((e) => {
        console.warn("[MindDump] webReady handshake failed", e);
        handshakeDone = true;
      });
  },

  on(event: string, cb: EventCallback): () => void {
    if (!listeners.has(event)) listeners.set(event, []);
    listeners.get(event)!.push(cb);
    return () => {
      const arr = listeners.get(event);
      if (arr) {
        const idx = arr.indexOf(cb);
        if (idx >= 0) arr.splice(idx, 1);
      }
    };
  },

  // ── v2 数据方法（异步） ─────────────────────────────────────────────────────

  /** 日期聚合：`[{date, count}]`（本地日，降序）。 */
  listDates(filterType?: string): Promise<{ date: string; count: number }[]> {
    return rpc<{ date: string; count: number }[]>(
      "getCapsuleDates",
      filterType && filterType !== "ALL" ? { type: filterType } : {},
    );
  },

  /** α2 按日分页轻量 DTO。 */
  listItemsByDate(
    date: string,
    opts: { limit?: number; offset?: number; filter?: string } = {},
  ): Promise<{ items: CapsuleListItemJson[]; hasMore: boolean }> {
    const params: Record<string, unknown> = { date, limit: opts.limit ?? 50, offset: opts.offset ?? 0 };
    if (opts.filter && opts.filter !== "ALL") params.type = opts.filter;
    return rpc("listCapsuleItemsByDate", params);
  },

  listArchivedDates(): Promise<{ date: string; count: number }[]> {
    return rpc("getArchivedCapsuleDates");
  },

  listArchivedItemsByDate(date: string, opts: { limit?: number; offset?: number } = {}): Promise<{
    items: CapsuleListItemJson[];
    hasMore: boolean;
  }> {
    return rpc("listArchivedItemsByDate", {
      date,
      limit: opts.limit ?? 50,
      offset: opts.offset ?? 0,
    });
  },

  /** 全文搜索（FTS 优先、LIKE 回落）。 */
  searchCapsules(query: string): Promise<{ ids: string[] }> {
    return rpc("searchCapsules", { query });
  },

  /** 全量胶囊聚合（含 todoItems / mediaItems）。 */
  getCapsule(id: string): Promise<CapsuleJson | null> {
    return rpc<CapsuleJson | null>("getCapsule", { id });
  },

  /**
   * 带基线保存（25 号 X3 / X6）：正文、类型、媒体轨一段事务落库，待办行随正文自动同步
   * （`todoItems` 入参已忽略）。带 `baseContent`（上次同步到的正文原文）时，库内正文已被
   * 别处修改会拒绝：`conflict_capsule_updated`。
   */
  saveCapsule(
    capsule: Partial<CapsuleJson> & { content: string; baseContent?: string },
  ): Promise<{ id: string; updatedAt?: number; content?: string }> {
    return rpc("saveCapsule", { capsule });
  },

  deleteCapsule(id: string): Promise<void> {
    return rpc("deleteCapsule", { id });
  },

  permanentlyDeleteCapsule(id: string): Promise<void> {
    return rpc("permanentlyDeleteCapsule", { id });
  },

  restoreCapsule(id: string): Promise<void> {
    return rpc("restoreCapsule", { id });
  },

  togglePinned(id: string): Promise<{ isPinned: boolean }> {
    return rpc("togglePinned", { id });
  },

  toggleFavorite(id: string): Promise<{ isFavorite: boolean }> {
    return rpc("toggleFavorite", { id });
  },

  /**
   * 显式目标态（25 号 §6.5），重复调用幂等。`expectedText` 是点击时的行文本，
   * 目标行已被别处改动时拒绝：`todo_text_mismatch`。
   */
  setTodoDone(capsuleId: string, index: number, done: boolean, expectedText?: string): Promise<{ applied: boolean }> {
    return rpc("setTodoDone", { capsuleId, index, done, ...(expectedText ? { expectedText } : {}) });
  },

  // 以下 5 个按序号寻址的待办 RPC，桥侧已改为「正文变换」实现；编辑器不再调用它们
  //（25 号 X5：轨卡是正文的派生视图），保留给其他宿主。
  getTodoItems(capsuleId: string): Promise<{ items: TodoItemJson[] }> {
    return rpc("getTodoItems", { capsuleId });
  },

  addTodoItem(capsuleId: string, text: string): Promise<{ order: number }> {
    return rpc("addTodoItem", { capsuleId, text });
  },

  updateTodoItem(capsuleId: string, index: number, text: string): Promise<void> {
    return rpc("updateTodoItem", { capsuleId, index, text });
  },

  toggleTodoItem(capsuleId: string, index: number): Promise<void> {
    return rpc("toggleTodoItem", { capsuleId, index });
  },

  deleteTodoItem(capsuleId: string, index: number): Promise<void> {
    return rpc("deleteTodoItem", { capsuleId, index });
  },

  reorderTodoItems(capsuleId: string, from: number, to: number): Promise<void> {
    return rpc("reorderTodoItems", { capsuleId, from, to });
  },

  getMediaItems(capsuleId: string): Promise<{ items: MediaItemJson[] }> {
    return rpc("getMediaItems", { capsuleId });
  },

  /** pickMedia 真 ActivityResult 桥；结果经 `mediaPicked {uris,requestId,source}` 事件回传。
   *  source: "gallery"（默认，系统照片选择器）| "camera"（系统相机，FileProvider 输出）。
   *  requestId 用于保活路由下区分发起页（Editor/Capture 同时挂载）。 */
  pickMedia(
    source: "gallery" | "camera" = "gallery",
    requestId: string = newMediaPickRequestId(),
  ): Promise<{ pending: boolean; requestId: string }> {
    return rpc<{ pending: boolean }>("pickMedia", { source, requestId }).then((r) => ({
      pending: !!r?.pending,
      requestId,
    }));
  },

  attachMediaItems(
    capsuleId: string,
    items: Array<{ uri: string; mimeType?: string; width?: number; height?: number; sizeBytes?: number }>,
  ): Promise<{ items: MediaItemJson[]; added?: MediaItemJson[] }> {
    return rpc("attachMediaItems", { capsuleId, items });
  },

  deleteMedia(capsuleId: string, index: number): Promise<void> {
    return rpc("deleteMedia", { capsuleId, index });
  },

  /** α3 设置通道（08 号 §6.2）。 */
  getSettings(): Promise<AppSettingsJson> {
    return rpc("getSettings");
  },

  /** 整体/增量写回：仅提供需要变更的字段。 */
  updateSettings(patch: Partial<AppSettingsJson>): Promise<AppSettingsJson> {
    return rpc("updateSettings", { patch });
  },

  /** 应用信息：bridge 版本 + 是否 Debug 构建（调试入口显示开关）。 */
  getAppInfo(): Promise<{ bridgeVersion: number; debuggable: boolean }> {
    return rpc("getAppInfo");
  },

  // ── 权限中心（08 号 §4 / 06 号计划） ─────────────────────────────────────────

  /** 读取 8 项权限状态；ids 省略时返回全部。 */
  getPermissionStatus(ids?: PermissionId[]): Promise<PermissionSnapshotJson> {
    return rpc("getPermissionStatus", ids && ids.length > 0 ? { ids } : {});
  },

  /** 运行时权限申请（挂起至用户选择）；仅 action=request 的项可调用。 */
  requestPermission(id: PermissionId): Promise<PermissionRequestResultJson> {
    return rpc("requestPermission", { id });
  },

  /** 特殊权限/系统页跳转；返回跳转前状态快照，回前台后由 appResume 刷新。 */
  openPermissionSettings(
    id: PermissionId,
  ): Promise<{ opened: boolean; item: PermissionStatusJson }> {
    return rpc("openPermissionSettings", { id });
  },

  // ── 语音 ───────────────────────────────────────────────────────────────────

  startVoiceCapture(): Promise<void> {
    return rpc("startVoiceCapture");
  },

  stopVoiceCapture(): Promise<void> {
    return rpc("stopVoiceCapture");
  },

  /** 音量键语音会话快照：SPA 就绪晚于开录时用于恢复录音态/显示听写条。
   *  consumeLastFinal=true 时取走（一次性）桥内兜底的最近 voiceFinal——
   *  事件在宿主 WebView JS 就绪前派发会被丢弃，靠这里补回文本。 */
  getVoiceCaptureState(consumeLastFinal = false): Promise<{
    active: boolean;
    traceId: string | null;
    endedTraceId: string | null;
    lastFinalText: string | null;
    lastFinalTraceId: string | null;
  }> {
    return rpc("getVoiceCaptureState", consumeLastFinal ? { consumeLastFinal: true } : {});
  },

  /** 悬浮录入宿主（CaptureHostActivity）内请求关窗；主界面 WebView 调用为 no-op。
   *  reason（08 号 T1.1）：saved=保存成功关窗（宿主触发 SAVE_SUCCESS 触感）｜
   *  cancel=取消/点外部关窗。缺省时桥侧按 cancel 处理，旧调用方语义不变。 */
  closeCaptureHost(opts?: { reason?: "saved" | "cancel" }): Promise<void> {
    return rpc("closeCaptureHost", opts?.reason ? { reason: opts.reason } : {});
  },

  async isVoiceModelInstalled(): Promise<boolean> {
    const r = await rpc<{ installed: boolean }>("isVoiceModelInstalled");
    return !!r.installed;
  },

  /** 调试（设置 · 调试页）：以音量键语音会话完全相同的 intent 启动悬浮录入宿主，
   *  绕过手势人工验证「触发 → 宿主开录 → 流式转写 → 定稿落盘」链路。
   *  仅 Debug 构建放行（桥侧同样门控，返回 debug_only）。 */
  debugStartVoiceCaptureHost(): Promise<{ traceId: string }> {
    return rpc("debugStartVoiceCaptureHost");
  },

  ensureVoiceEngine(): Promise<void> {
    return rpc("ensureVoiceEngine");
  },

  // ── 录音波形条（ui/编辑页录音波形条-生成逻辑与交互设计.html §5）──────────────

  /** 波形条数据：sidecar 直读或 legacy 懒算。ok=false 时 reason: file_missing | peaks_failed。 */
  getVoiceWaveform(capsuleId: string): Promise<VoiceWaveformJson> {
    return rpc("getVoiceWaveform", { capsuleId });
  },

  /** 播放该胶囊录音；换段 = 旧停新播。进度经 `voicePlayback` 事件 200ms 节流推送。 */
  playVoice(capsuleId: string): Promise<void> {
    return rpc("playVoice", { capsuleId });
  },

  pauseVoice(): Promise<void> {
    return rpc("pauseVoice");
  },

  /** 拖动 seek；idle（无播放会话）为 no-op。 */
  seekVoice(positionMs: number): Promise<void> {
    return rpc("seekVoice", { positionMs });
  },

  /** 长按交给系统应用打开（chooser）。ok=false 时 reason: file_missing | no_handler | start_failed。 */
  openVoiceExternally(capsuleId: string): Promise<{ ok: boolean; reason?: string }> {
    return rpc("openVoiceExternally", { capsuleId });
  },

  // ── 兼容层（旧 17 同步方法；SPA 迁移完成后摘除） ─────────────────────────────

  legacy: {
    getCapsuleDates(filterType?: string): string[] {
      const bridge = getBridge();
      if (!bridge) return [];
      const filter = filterType && filterType !== "ALL" ? JSON.stringify({ type: filterType }) : "";
      return safeParse(bridge.getCapsuleDates(filter || ""), []);
    },
    getCapsulesByDate(date: string, filterType?: string): any[] {
      const bridge = getBridge();
      if (!bridge) return [];
      const filter = filterType && filterType !== "ALL" ? JSON.stringify({ type: filterType }) : "";
      return safeParse(bridge.getCapsulesByDate(date, filter || ""), []);
    },
    getCapsule(id: string): any {
      const bridge = getBridge();
      if (!bridge) return null;
      return safeParse(bridge.getCapsule(id), null);
    },
    saveCapsule(capsule: any): { id: string } {
      const bridge = getBridge();
      if (!bridge) throw new Error("JSBridge not available");
      return safeParse(bridge.saveCapsule(JSON.stringify(capsule)), { id: "" });
    },
    startVoiceCapture(): void {
      getBridge()?.startVoiceCapture();
    },
    stopVoiceCapture(): void {
      getBridge()?.stopVoiceCapture();
    },
    isVoiceModelInstalled(): boolean {
      return safeParse<{ installed?: boolean }>(getBridge()?.isVoiceModelInstalled() ?? "{}", { installed: false }).installed === true;
    },
    ensureVoiceEngine(): void {
      getBridge()?.ensureVoiceEngine();
    },
  },
};

function safeParse<T>(raw: string | undefined, fallback: T): T {
  if (typeof raw !== "string") return fallback;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

export function isHandshakeDone(): boolean {
  return handshakeDone;
}

// ── JSON 契约类型 ───────────────────────────────────────────────────────────────

export interface CapsuleListItemJson {
  id: string;
  content: string;
  capsuleType: "RED" | "ORANGE" | "YELLOW" | "GREEN" | "BLUE";
  contentMode: "NOTE" | "TODO";
  inputMethod: string;
  source: string;
  attributionSource: string | null;
  createdAt: number;
  updatedAt: number;
  isPinned: boolean;
  isFavorite: boolean;
  tags: string[];
  relatedCapsuleId: string | null;
  todoTotalCount: number;
  todoCompletedCount: number;
  mediaCount: number;
  firstMediaUri: string | null;
  /** 前 4 张附件同源 URL（卡片微缩略图）。 */
  mediaPreviewUris?: string[];
  hasVoice: boolean;
}

export interface TodoItemJson {
  id?: number;
  text: string;
  completed: boolean;
  order: number;
}

export interface MediaItemJson {
  id?: number;
  uri: string;
  mimeType: string;
  width?: number | null;
  height?: number | null;
  sizeBytes?: number | null;
  order?: number;
}

export interface CapsuleJson {
  id: string;
  content: string;
  capsuleType: string;
  contentMode: string;
  inputMethod: string;
  tags: string[];
  source: string;
  attributionSource: string | null;
  voiceRecordingPath: string | null;
  isPinned: boolean;
  isFavorite: boolean;
  relatedCapsuleId: string | null;
  createdAt: number;
  updatedAt: number;
  todoItems: TodoItemJson[];
  mediaItems: MediaItemJson[];
}

// ── 录音波形条 JSON 契约（ui/编辑页录音波形条-生成逻辑与交互设计.html §5）──────

export interface VoiceWaveformJson {
  ok: boolean;
  /** ok=false：file_missing（录音文件已被清理）| peaks_failed。 */
  reason?: string;
  /** cached = sidecar 直读；computed = legacy WAV 懒算（已补写缓存）。 */
  source?: "cached" | "computed";
  bars: number;
  durMs: number;
  /** 归一化峰值（0~1），长度 = bars。 */
  peaks: number[];
}

/** 原生 → SPA 播放进度事件（200ms 节流）。 */
export interface VoicePlaybackEventJson {
  capsuleId: string;
  state: "idle" | "playing" | "paused" | "error";
  positionMs: number;
  durationMs: number;
}

export interface ThresholdInfoJson {
  tTriggerMs: number;
  tTriggerMinMs: number;
  tTriggerMaxMs: number;
  tKbMs: number;
  tKbMinMs: number;
  tKbMaxMs: number;
  tLatchMs: number;
  tLatchMaxMs: number;
}

export interface AppSettingsJson {
  isVolumeTriggerEnabled: boolean;
  volumeTriggerKey: "volume_down" | "volume_up";
  longPressThresholdMs: number;
  volumeHoldAutorecordArmMs: number;
  volumeKeyKeyboardThresholdMs: number;
  autoCleanupImages: boolean;
  showSmartSidebarHandle: boolean;
  /** 智能侧边栏布局（21 号 §3.4）：侧边 left|right。 */
  smartSidebarSide: "left" | "right";
  /** 把手垂直位置，视口高度百分比 0.08–0.92；面板宽高自适应，不再持久化。 */
  smartSidebarHandleYPct: number;
  /** 把手外观（23 号 §12.10，参考 ColorOS 浮标）：常驻 always | 自动隐藏 auto_hide。 */
  handleDisplayMode: "always" | "auto_hide";
  /** 把手大小缩放 0.80–1.40（仅视觉胶囊，热区不变）。 */
  handleSizeScale: number;
  /** 把手透明度 0.30–1.00（默认 0.55）。 */
  handleOpacity: number;
  /** 外观：全局玻璃透明度 0.30–1.00（默认 0.78；R-07 单源，写入后全玻璃面热生效）。 */
  glassAlpha: number;
  glassAlphaMin: number;
  glassAlphaMax: number;
  /** 外观：主题 auto|light|dark。 */
  theme: "auto" | "light" | "dark";
  /** 外观：新建胶囊默认类型（五色语义）。 */
  defaultCapsuleType: string;
  thresholds: ThresholdInfoJson;
}

// ── 权限中心 JSON 契约（08 号 §4.3 / 06 号计划 §4.2） ─────────────────────────────

export type PermissionId =
  | "accessibility"
  | "microphone"
  | "camera"
  | "notifications"
  | "exact_alarm"
  | "full_screen_intent"
  | "overlay"
  | "autostart";

export type PermissionState =
  | "granted"
  | "denied"
  | "permanently_denied"
  | "disabled"
  | "needs_attention"
  | "not_applicable"
  | "unknown";

export type PermissionAction = "request" | "open_settings" | "none";

export type PermissionSettingsAction =
  | "accessibility"
  | "notification"
  | "exact_alarm"
  | "full_screen_intent"
  | "overlay"
  | "autostart"
  | "app_details";

export interface PermissionStatusJson {
  id: PermissionId;
  state: PermissionState;
  granted: boolean;
  action: PermissionAction;
  settingsAction: PermissionSettingsAction | null;
  detail: string | null;
  apiLevel: number;
}

export interface PermissionSnapshotJson {
  checkedAt: number;
  items: PermissionStatusJson[];
}

export interface PermissionRequestResultJson {
  result: "granted" | "denied" | "permanently_denied";
  item: PermissionStatusJson;
}
