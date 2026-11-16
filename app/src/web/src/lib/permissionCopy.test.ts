import { describe, expect, it } from "vitest";
import type { PermissionId, PermissionStatusJson } from "../bridge/native";
import {
  PERMISSION_ORDER,
  mergePermissionItem,
  permissionActionLabel,
  permissionStateLabel,
  permissionTone,
  summarizePermissions,
} from "./permissionCopy";

function status(
  id: PermissionId,
  overrides: Partial<PermissionStatusJson> = {},
): PermissionStatusJson {
  return {
    id,
    state: "granted",
    granted: true,
    action: "none",
    settingsAction: null,
    detail: null,
    apiLevel: 34,
    ...overrides,
  };
}

describe("permissionCopy", () => {
  it("keeps the UI order stable", () => {
    expect(PERMISSION_ORDER).toEqual([
      "accessibility",
      "microphone",
      "notifications",
      "exact_alarm",
      "full_screen_intent",
      "camera",
      "overlay",
      "autostart",
    ]);
  });

  it("summarizes only required missing permissions", () => {
    const summary = summarizePermissions([
      status("accessibility", { state: "denied", granted: false, action: "open_settings" }),
      status("microphone", { state: "denied", granted: false, action: "request" }),
      status("notifications"),
      status("exact_alarm"),
      status("camera", { state: "denied", granted: false, action: "request" }),
      status("overlay", { state: "denied", granted: false, action: "open_settings" }),
    ]);

    expect(summary.missingRequired).toBe(2);
    expect(summary.warnings).toBe(2);
    expect(summary.text).toContain("2 项权限未开启");
    expect(summary.tone).toBe("warn");
  });

  it("does not raise a banner for optional missing permissions", () => {
    const summary = summarizePermissions([
      status("accessibility"),
      status("microphone"),
      status("notifications"),
      status("exact_alarm"),
      status("camera", { state: "denied", granted: false, action: "request" }),
    ]);

    expect(summary.missingRequired).toBe(0);
    expect(summary.text).toBeNull();
    expect(summary.tone).toBe("ok");
  });

  it("excludes not applicable from missing count", () => {
    const summary = summarizePermissions([
      status("accessibility"),
      status("microphone"),
      status("notifications"),
      status("exact_alarm", {
        state: "not_applicable",
        granted: true,
        action: "none",
      }),
    ]);

    expect(summary.missingRequired).toBe(0);
  });

  it("labels permanently denied actions with app settings", () => {
    expect(
      permissionActionLabel(
        status("microphone", {
          state: "permanently_denied",
          granted: false,
          action: "open_settings",
          settingsAction: "app_details",
        }),
      ),
    ).toBe("去应用设置");
  });

  it("maps state labels and tones", () => {
    expect(permissionStateLabel("needs_attention")).toBe("需检查");
    expect(permissionStateLabel("not_applicable")).toBe("系统无需设置");
    expect(permissionTone("granted")).toBe("ok");
    expect(permissionTone("unknown")).toBe("muted");
    expect(permissionTone("denied")).toBe("warn");
  });

  it("replaces one item and keeps UI order", () => {
    const snapshot = {
      checkedAt: 1,
      items: [status("microphone"), status("accessibility")],
    };
    const merged = mergePermissionItem(
      snapshot,
      status("microphone", { state: "denied", granted: false, action: "request" }),
    );

    expect(merged.items.map((item) => item.id)).toEqual(["accessibility", "microphone"]);
    expect(merged.items[1].state).toBe("denied");
    expect(merged.checkedAt).toBeGreaterThan(1);
  });
});
