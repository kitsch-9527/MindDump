import { describe, expect, it } from "vitest";
import type { AppSettingsJson, PermissionSnapshotJson } from "../bridge/native";
import {
  appearanceSummary,
  generalSummary,
  permissionSummary,
  sidebarSummary,
  triggerSummary,
  voiceSummary,
} from "./settingsSummary";

/** 09 号《设置分类导航改造计划》§6：首页行摘要派生。 */
describe("settingsSummary", () => {
  const base: AppSettingsJson = {
    isVolumeTriggerEnabled: true,
    volumeTriggerKey: "volume_down",
    longPressThresholdMs: 650,
    volumeHoldAutorecordArmMs: 0,
    volumeKeyKeyboardThresholdMs: 220,
    autoCleanupImages: true,
    showSmartSidebarHandle: true,
    smartSidebarSide: "right",
    smartSidebarHandleYPct: 0.5,
    handleDisplayMode: "always",
    handleSizeScale: 1.0,
    handleOpacity: 0.55,
    glassAlpha: 0.78,
    glassAlphaMin: 0.3,
    glassAlphaMax: 1.0,
    theme: "auto",
    defaultCapsuleType: "BLUE",
    thresholds: {
      tTriggerMinMs: 50,
      tTriggerMaxMs: 2000,
      tKbMinMs: 150,
      tKbMaxMs: 400,
      tLatchMaxMs: 3000,
    },
  } as unknown as AppSettingsJson;

  it("trigger: 开 → 键位 + T_trigger；关 → 已关闭", () => {
    expect(triggerSummary(base)).toBe("音量下键 · 650ms");
    expect(triggerSummary({ ...base, volumeTriggerKey: "volume_up" })).toBe("音量上键 · 650ms");
    expect(triggerSummary({ ...base, isVolumeTriggerEnabled: false })).toBe("已关闭");
  });

  it("sidebar: 开 → 侧边 + 显示模式；关 → 已关闭", () => {
    expect(sidebarSummary(base)).toBe("右侧 · 常驻");
    expect(sidebarSummary({ ...base, smartSidebarSide: "left", handleDisplayMode: "auto_hide" })).toBe(
      "左侧 · 自动隐藏",
    );
    expect(sidebarSummary({ ...base, showSmartSidebarHandle: false })).toBe("已关闭");
  });

  it("voice: 模型安装状态", () => {
    expect(voiceSummary(true)).toBe("模型已安装");
    expect(voiceSummary(false)).toBe("模型未安装");
  });

  it("appearance: 主题 + 玻璃百分比", () => {
    expect(appearanceSummary(base)).toBe("跟随系统 · 玻璃 78%");
    expect(appearanceSummary({ ...base, theme: "dark", glassAlpha: 0.5 })).toBe("深色 · 玻璃 50%");
  });

  it("general: 自动清理开关", () => {
    expect(generalSummary(base)).toBe("自动清理开");
    expect(generalSummary({ ...base, autoCleanupImages: false })).toBe("自动清理关");
  });

  it("permission: N/8 已授权 + 需注意计数角标；快照未就绪 → 检查中", () => {
    const snap = (states: string[]): PermissionSnapshotJson =>
      ({
        checkedAt: 0,
        items: states.map((state, i) => ({
          id: `p${i}` as any,
          state: state as any,
          granted: state === "granted",
          action: "none" as const,
          settingsAction: null,
          detail: null,
          apiLevel: 34,
        })),
      }) as unknown as PermissionSnapshotJson;

    expect(permissionSummary(null)).toEqual({ text: "检查中…", attention: false, granted: 0, total: 0 });

    const s = permissionSummary(snap(["granted", "granted", "granted", "granted", "granted", "needs_attention", "denied", "not_applicable"]));
    expect(s.text).toBe("5/8 已授权 · 1 项需注意");
    expect(s.attention).toBe(true);
    expect(s.granted).toBe(5);
    expect(s.total).toBe(8);

    const all = permissionSummary(snap(["granted", "granted", "granted", "granted", "granted", "granted", "granted", "granted"]));
    expect(all.text).toBe("8/8 已授权");
    expect(all.attention).toBe(false);
  });
});
