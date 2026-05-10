import { writable } from "svelte/store";
import { Native } from "../bridge/native";

export interface AppSettings {
  isVolumeTriggerEnabled: boolean;
  longPressThresholdMs: number;
  volumeTriggerKey: "volume_down" | "volume_up";
  volumeHoldAutorecordArmMs: number;
  showSmartSidebarHandle: boolean;
  enableFnsSync: boolean;
  fnsServerUrl: string;
  fnsVault: string;
  fnsToken: string;
  syncMode: string;
  notePathPrefix: string;
  fnsClientDeviceName: string;
  fnsAutoSyncOnHomeOpen: boolean;
  fnsAutoSyncOnEditorOpen: boolean;
  fnsPeriodicSyncIntervalSeconds: number;
  multiFileFormat: string;
  enableTagsInFrontmatter: boolean;
  useFixedTag: boolean;
  fixedTag: string;
}

export const settings = writable<AppSettings | null>(null);
export const bridgeReady = writable(false);

export async function loadSettings(): Promise<void> {
  try {
    const s = await Native.getSettings();
    settings.set(s);
  } catch (e) {
    console.error("Failed to load settings", e);
  }
}

export async function saveSettings(updated: Partial<AppSettings>): Promise<void> {
  try {
    await Native.updateSettings(updated);
    await loadSettings();
  } catch (e) {
    console.error("Failed to save settings", e);
  }
}

// Check if bridge is available
if (Native.ready()) {
  bridgeReady.set(true);
}
