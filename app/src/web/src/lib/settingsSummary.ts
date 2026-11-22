import type { AppSettingsJson, PermissionSnapshotJson } from "../bridge/native";

/**
 * 设置分类导航首页行摘要（09 号计划 §6）：由 settings / 权限快照派生，
 * 纯函数可单测。改子页控件 → settingsStore 更新 → 首页行摘要联动。
 */

const THEME_LABEL: Record<AppSettingsJson["theme"], string> = {
  auto: "跟随系统",
  light: "浅色",
  dark: "深色",
};

export function triggerSummary(s: AppSettingsJson): string {
  if (!s.isVolumeTriggerEnabled) return "已关闭";
  const key = s.volumeTriggerKey === "volume_up" ? "音量上键" : "音量下键";
  return `${key} · ${s.longPressThresholdMs}ms`;
}

export function sidebarSummary(s: AppSettingsJson): string {
  if (!s.showSmartSidebarHandle) return "已关闭";
  const side = s.smartSidebarSide === "left" ? "左侧" : "右侧";
  const mode = s.handleDisplayMode === "auto_hide" ? "自动隐藏" : "常驻";
  return `${side} · ${mode}`;
}

export function voiceSummary(modelInstalled: boolean): string {
  return modelInstalled ? "模型已安装" : "模型未安装";
}

export function appearanceSummary(s: AppSettingsJson): string {
  return `${THEME_LABEL[s.theme]} · 玻璃 ${Math.round(s.glassAlpha * 100)}%`;
}

export function generalSummary(s: AppSettingsJson): string {
  return s.autoCleanupImages ? "自动清理开" : "自动清理关";
}

export interface PermissionSummary {
  text: string;
  /** needs_attention>0 时首页行尾/横幅显示橙点角标。 */
  attention: boolean;
  granted: number;
  total: number;
}

export function permissionSummary(
  snapshot: PermissionSnapshotJson | null,
): PermissionSummary {
  const items = snapshot?.items ?? [];
  const total = items.length;
  const granted = items.filter((i) => i.granted).length;
  const attention = items.filter((i) => i.state === "needs_attention").length;
  if (total === 0) {
    return { text: "检查中…", attention: false, granted: 0, total: 0 };
  }
  let text = `${granted}/${total} 已授权`;
  if (attention > 0) text += ` · ${attention} 项需注意`;
  return { text, attention: attention > 0, granted, total };
}
