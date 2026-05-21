interface SettingsJson {
  isVolumeTriggerEnabled: boolean
  longPressThresholdMs: number
  volumeTriggerKey: 'volume_down' | 'volume_up'
  volumeHoldAutorecordArmMs: number
  autoCleanupImages: boolean
  showSmartSidebarHandle: boolean
  enableFnsSync: boolean
  fnsServerUrl: string
  fnsVault: string
  fnsToken: string
  syncMode: string
  notePathPrefix: string
  fnsClientDeviceName: string
  fnsAutoSyncOnHomeOpen: boolean
  fnsAutoSyncOnEditorOpen: boolean
  fnsPeriodicSyncIntervalSeconds: number
  multiFileFormat: string
  enableTagsInFrontmatter: boolean
  useFixedTag: boolean
  fixedTag: string
}

interface SyncResult {
  success?: boolean
  error?: string
  skipped?: boolean
}

interface EventPayload {
  [key: string]: any
}

interface AndroidBridge {
  getCapsuleDates(filterJson: string): string;
  getCapsulesByDate(date: string, filterJson: string): string;
  getCapsule(id: string): string;
  getArchivedCapsuleDates(): string;
  getArchivedCapsulesByDate(date: string): string;
  saveCapsule(json: string): string;
  deleteCapsule(id: string): string;
  permanentlyDeleteCapsule(id: string): string;
  restoreCapsule(id: string): string;
  addTodoItem(capsuleId: string, text: string): string;
  updateTodoItem(capsuleId: string, index: number, text: string): string;
  toggleTodoItem(capsuleId: string, index: number): string;
  deleteTodoItem(capsuleId: string, index: number): string;
  reorderTodoItems(capsuleId: string, fromIndex: number, toIndex: number): string;
  pickMedia(): string;
  uploadMedia(path: string, mimeType: string): string;
  deleteMedia(capsuleId: string, mediaIndex: number): string;
  getAppSettings(): string;
  getSettings(): string;
  updateSettings(json: string): string;
  checkOverlayPermission(): string;
  requestOverlayPermission(): void;
  checkAccessibilityService(): string;
  openAccessibilitySettings(): void;
  checkAutostartPermission(): string;
  requestAutostartPermission(): void;
  startVoiceCapture(mode: string): string;
  stopVoiceCapture(): string;
  playVoiceRecording(capsuleId: string): string;
  isModelInstalled(): string;
  startModelInstall(): string;
}

type EventCallback = (payload: any) => void;
const listeners: Map<string, EventCallback[]> = new Map();

function getBridge(): AndroidBridge | null {
  if (typeof window !== "undefined" && (window as any).__mdBridge) {
    return (window as any).__mdBridge as AndroidBridge;
  }
  return null;
}

function call<T>(method: string, ...args: any[]): T {
  const bridge = getBridge();
  if (!bridge) {
    throw new Error("JSBridge not available");
  }
  const fn = (bridge as any)[method] as (...a: any[]) => string;
  if (typeof fn !== "function") {
    throw new Error(`Bridge method ${method} not found`);
  }
  const result: string = fn.call(bridge, ...args);
  try {
    return JSON.parse(result) as T;
  } catch {
    return result as any;
  }
}

export const Native = {
  ready(): boolean {
    return getBridge() !== null;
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

  emit(event: string, payload: any): void {
    const arr = listeners.get(event);
    if (arr) arr.forEach((cb) => cb(payload));
  },

  getCapsuleDates(filterType?: string): string[] {
    const filter = filterType && filterType !== "ALL" ? JSON.stringify({ type: filterType }) : "";
    return call<string[]>("getCapsuleDates", filter || "");
  },

  getCapsulesByDate(date: string, filterType?: string): any[] {
    const filter = filterType && filterType !== "ALL" ? JSON.stringify({ type: filterType }) : "";
    return call<any[]>("getCapsulesByDate", date, filter || "");
  },

  getCapsule(id: string): any {
    return call<any>("getCapsule", id);
  },

  saveCapsule(capsule: any): { id: string } {
    return call<{ id: string }>("saveCapsule", JSON.stringify(capsule));
  },

  addMedia(capsuleId: string, uri: string, mimeType: string): any {
    return call<any>("addMedia", capsuleId, uri, mimeType);
  },

  deleteCapsule(id: string): void {
    call<void>("deleteCapsule", id);
  },

  restoreCapsule(id: string): void {
    call<void>("restoreCapsule", id);
  },

  permanentlyDeleteCapsule(id: string): void {
    call<void>("permanentlyDeleteCapsule", id);
  },

  permanentlyDeleteAllArchived(): void {
    call<void>("deleteHardAllArchived");
  },

  getArchivedCapsuleDates(): string[] {
    return call<string[]>("getArchivedCapsuleDates");
  },

  getArchivedCapsulesByDate(date: string): any[] {
    return call<any[]>("getArchivedCapsulesByDate", date);
  },

  listDeletedCapsules(): any[] {
    return call<any[]>("listDeletedCapsules");
  },

  addTodoItem(capsuleId: string, text: string): any {
    return call<any>("addTodoItem", capsuleId, text);
  },

  updateTodoItem(capsuleId: string, index: number, text: string): void {
    call<void>("updateTodoItem", capsuleId, index, text);
  },

  toggleTodoItem(capsuleId: string, index: number): void {
    call<void>("toggleTodoItem", capsuleId, index);
  },

  deleteTodoItem(capsuleId: string, index: number): void {
    call<void>("deleteTodoItem", capsuleId, index);
  },

  reorderTodoItems(capsuleId: string, fromIndex: number, toIndex: number): void {
    call<void>("reorderTodoItems", capsuleId, fromIndex, toIndex);
  },

  pickMedia(): any[] {
    return call<any[]>("pickMedia");
  },

  uploadMedia(path: string, mimeType: string): { uri: string } {
    return call<{ uri: string }>("uploadMedia", path, mimeType);
  },

  deleteMedia(capsuleId: string, mediaIndex: number): void {
    call<void>("deleteMedia", capsuleId, mediaIndex);
  },

  getAppSettings(): any {
    return call<any>("getAppSettings");
  },

  async getSettings(): Promise<SettingsJson> {
    return call<SettingsJson>("getSettings");
  },

  async updateSettings(json: Partial<SettingsJson>): Promise<void> {
    call<void>("updateSettings", JSON.stringify(json));
  },

  checkOverlayPermission(): boolean {
    return call<boolean>("checkOverlayPermission");
  },

  requestOverlayPermission(): void {
    call<void>("requestOverlayPermission");
  },

  checkAccessibilityService(): boolean {
    return call<boolean>("checkAccessibilityService");
  },

  openAccessibilitySettings(): void {
    call<void>("openAccessibilitySettings");
  },

  checkAutostartPermission(): boolean {
    return call<boolean>("checkAutostartPermission");
  },

  requestAutostartPermission(): void {
    call<void>("requestAutostartPermission");
  },

  startVoiceCapture(mode: string): { error?: string; status?: string; mode?: string } {
    return call<{ error?: string; status?: string; mode?: string }>("startVoiceCapture", mode);
  },

  stopVoiceCapture(): void {
    call<void>("stopVoiceCapture");
  },

  playVoiceRecording(capsuleId: string): { error?: string; path?: string; uri?: string } {
    return call<{ error?: string; path?: string; uri?: string }>("playVoiceRecording", capsuleId);
  },

  isModelInstalled(): { installed: boolean } {
    return call<{ installed: boolean }>("isModelInstalled");
  },

  startModelInstall(): { status: string } {
    return call<{ status: string }>("startModelInstall");
  },

  triggerSync(): Promise<SyncResult> {
    return new Promise((resolve) => {
      const unsub = Native.on("syncComplete", (payload: unknown) => {
        unsub();
        resolve(payload as SyncResult);
      });
      call<void>("triggerSync");
    });
  },
};
