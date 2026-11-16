import { writable } from "svelte/store";
import {
  Native,
  type PermissionId,
  type PermissionRequestResultJson,
  type PermissionSnapshotJson,
  type PermissionStatusJson,
} from "../bridge/native";
import { mergePermissionItem } from "../lib/permissionCopy";

/** 权限状态单源：Settings 权限组与 Home 健康横幅共享。 */
export const permissionSnapshot = writable<PermissionSnapshotJson | null>(null);
export const permissionLoading = writable(false);
export const permissionError = writable<string | null>(null);

let initialized = false;

function errorMessage(error: unknown): string {
  return String((error as { message?: string } | undefined)?.message ?? error);
}

export async function refreshPermissions(ids?: PermissionId[]): Promise<void> {
  permissionLoading.set(true);
  permissionError.set(null);
  try {
    const snapshot = await Native.getPermissionStatus(ids);
    permissionSnapshot.set(snapshot);
  } catch (error) {
    permissionError.set(errorMessage(error));
  } finally {
    permissionLoading.set(false);
  }
}

export async function requestPermission(
  id: PermissionId,
): Promise<PermissionRequestResultJson | null> {
  permissionError.set(null);
  try {
    const result = await Native.requestPermission(id);
    permissionSnapshot.update((snapshot) => mergePermissionItem(snapshot, result.item));
    return result;
  } catch (error) {
    permissionError.set(errorMessage(error));
    return null;
  }
}

export async function openPermissionSettings(id: PermissionId): Promise<boolean> {
  permissionError.set(null);
  try {
    const result = await Native.openPermissionSettings(id);
    if (result.item) {
      permissionSnapshot.update((snapshot) => mergePermissionItem(snapshot, result.item));
    }
    return result.opened;
  } catch (error) {
    permissionError.set(errorMessage(error));
    return false;
  }
}

/**
 * 全局初始化：appResume 后刷新；浏览器开发环境用 visibilitychange 兜底。
 * 幂等，重复调用不会重复注册。
 */
export function initializePermissionCenter(): void {
  if (initialized) return;
  initialized = true;
  Native.on("appResume", () => {
    void refreshPermissions();
  });
  if (typeof document !== "undefined") {
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden) void refreshPermissions();
    });
  }
  void refreshPermissions();
}
