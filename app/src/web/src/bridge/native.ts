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

  saveCapsule(capsule: Partial<CapsuleJson> & { content: string }): Promise<{ id: string }> {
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

  /** α2：pickMedia 真 ActivityResult 桥；结果经 `mediaPicked {uris}` 事件回传。 */
  pickMedia(): Promise<void> {
    return rpc("pickMedia");
  },

  attachMediaItems(
    capsuleId: string,
    items: Array<{ uri: string; mimeType?: string; width?: number; height?: number; sizeBytes?: number }>,
  ): Promise<void> {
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

  // ── 语音 ───────────────────────────────────────────────────────────────────

  startVoiceCapture(): Promise<void> {
    return rpc("startVoiceCapture");
  },

  stopVoiceCapture(): Promise<void> {
    return rpc("stopVoiceCapture");
  },

  async isVoiceModelInstalled(): Promise<boolean> {
    const r = await rpc<{ installed: boolean }>("isVoiceModelInstalled");
    return !!r.installed;
  },

  ensureVoiceEngine(): Promise<void> {
    return rpc("ensureVoiceEngine");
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
  thresholds: ThresholdInfoJson;
}
