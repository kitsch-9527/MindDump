import type {
  PermissionId,
  PermissionSnapshotJson,
  PermissionState,
  PermissionStatusJson,
} from "../bridge/native";

export const PERMISSION_ORDER: PermissionId[] = [
  "accessibility",
  "microphone",
  "notifications",
  "exact_alarm",
  "full_screen_intent",
  "camera",
  "overlay",
  "autostart",
];

export interface PermissionCopy {
  title: string;
  description: string;
  missing: string;
}

export const PERMISSION_COPY: Record<PermissionId, PermissionCopy> = {
  accessibility: {
    title: "无障碍服务",
    description: "音量键手势与悬浮把手的基础能力；仅监听音量键，不读取屏幕内容。",
    missing:
      "未开启将无法使用音量键触发与边缘把手；部分系统（如 ColorOS 16）的安全策略可能自动关闭它，请重新开启。",
  },
  microphone: {
    title: "麦克风",
    description: "语音录入与语音测试。",
    missing: "未开启时只能使用键盘输入。",
  },
  camera: {
    title: "相机",
    description: "拍照附件。",
    missing: "未开启时可从相册选择图片。",
  },
  notifications: {
    title: "通知",
    description: "提醒、回退通知与录音常驻通知。",
    missing: "未开启时提醒不会弹出。",
  },
  exact_alarm: {
    title: "精确闹钟",
    description: "提醒按时触发。",
    missing: "未开启时提醒可能延迟。",
  },
  full_screen_intent: {
    title: "全屏通知",
    description: "锁屏时直达提醒。",
    missing: "未开启时降级为普通通知。",
  },
  overlay: {
    title: "悬浮窗",
    description: "把手的备用悬浮通道。",
    missing: "无障碍可用时不影响使用。",
  },
  autostart: {
    title: "自启动",
    description: "开机后恢复触发与提醒。",
    missing: "部分厂商系统无法自动确认，请手动检查。",
  },
};

export const PERMISSION_STATE_LABEL: Record<PermissionState, string> = {
  granted: "已开启",
  denied: "未开启",
  permanently_denied: "已被拒绝",
  disabled: "系统已关闭",
  needs_attention: "需检查",
  not_applicable: "系统无需设置",
  unknown: "无法自动确认",
};

export function permissionTitle(id: PermissionId): string {
  return PERMISSION_COPY[id]?.title ?? id;
}

export function permissionDescription(id: PermissionId): string {
  return PERMISSION_COPY[id]?.description ?? "";
}

export function permissionMissingHint(id: PermissionId): string {
  return PERMISSION_COPY[id]?.missing ?? "";
}

export function permissionStateLabel(state: PermissionState): string {
  return PERMISSION_STATE_LABEL[state] ?? state;
}

export function permissionActionLabel(item: PermissionStatusJson): string {
  if (item.action === "request") return "允许";
  if (item.action === "open_settings") {
    return item.state === "permanently_denied" ? "去应用设置" : "去设置";
  }
  return "";
}

export type PermissionTone = "ok" | "warn" | "danger" | "muted";

export function permissionTone(state: PermissionState): PermissionTone {
  if (state === "granted") return "ok";
  if (state === "not_applicable" || state === "unknown") return "muted";
  return "warn";
}

export interface PermissionSummary {
  missingRequired: number;
  warnings: number;
  text: string | null;
  /** 厂商安全策略引导（如 ColorOS 16 自动关闭无障碍）；仅 a11y 缺失且系统较新时给出。 */
  hint: string | null;
  tone: PermissionTone;
}

const REQUIRED_IDS: PermissionId[] = [
  "accessibility",
  "microphone",
  "notifications",
  "exact_alarm",
];

/**
 * ColorOS 16（API 36，2026-11-29 PLY110 真机取证）等厂商系统会由安全策略在开机后
 * ~15s 清空第三方无障碍开关（docs/设计/23 §12.9 实测记录）。a11y 缺失且系统足够新时，
 * 横幅附上针对性引导，避免用户误以为应用自身崩溃。
 */
export function a11yPolicyHint(apiLevel: number): string | null {
  if (apiLevel < 36) return null;
  return "ColorOS 16 等系统的安全策略可能在开机或清理后台后自动关闭无障碍服务：重新开启即可恢复；若反复失效，请在手机管家中允许自启动与后台运行。";
}

/** 摘要只统计必需项；可选能力（相机/悬浮窗/自启动）不制造红色横幅。 */
export function summarizePermissions(items: PermissionStatusJson[]): PermissionSummary {
  const map = new Map(items.map((item) => [item.id, item]));
  const missingRequired = REQUIRED_IDS.filter((id) => {
    const item = map.get(id);
    return item !== undefined && !item.granted && item.state !== "not_applicable";
  }).length;
  const warnings = items.filter(
    (item) =>
      !item.granted &&
      item.state !== "not_applicable" &&
      !REQUIRED_IDS.includes(item.id),
  ).length;

  // 无障碍是核心触发通道：缺失时单独升级为红色横幅 + 专项文案（覆盖被系统清洗的常见场景）。
  const a11y = map.get("accessibility");
  if (a11y !== undefined && !a11y.granted && a11y.state !== "not_applicable") {
    return {
      missingRequired,
      warnings,
      text: "无障碍服务已失效：音量键触发与边缘把手不可用，点「去设置」重新开启。",
      hint: a11yPolicyHint(a11y.apiLevel),
      tone: "danger",
    };
  }

  if (missingRequired === 0) {
    return { missingRequired, warnings, text: null, hint: null, tone: "ok" };
  }
  return {
    missingRequired,
    warnings,
    text: `${missingRequired} 项权限未开启，可能影响音量键触发、语音或提醒。`,
    hint: null,
    tone: "warn",
  };
}

/** 单项请求/跳转返回后合并，避免整页重拉造成闪烁。 */
export function mergePermissionItem(
  snapshot: PermissionSnapshotJson | null,
  item: PermissionStatusJson,
): PermissionSnapshotJson {
  const base = snapshot?.items ?? [];
  const items = base.some((existing) => existing.id === item.id)
    ? base.map((existing) => (existing.id === item.id ? item : existing))
    : [...base, item];
  return {
    checkedAt: Date.now(),
    items: PERMISSION_ORDER.map((id) => items.find((i) => i.id === id)).filter(
      (i): i is PermissionStatusJson => i !== undefined,
    ),
  };
}
