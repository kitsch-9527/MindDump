import { describe, it, expect, vi, beforeEach } from "vitest";
import { fireEvent } from "@testing-library/svelte";
import { tick } from "svelte";

vi.mock("../bridge/native", () => {
  const defaultSettings = {
    isVolumeTriggerEnabled: false,
    longPressThresholdMs: 650,
    volumeTriggerKey: "volume_down",
    volumeHoldAutorecordArmMs: 0,
    autoCleanupImages: true,
    showSmartSidebarHandle: false,
    enableFnsSync: false,
    fnsServerUrl: "",
    fnsVault: "",
    fnsToken: "",
    syncMode: "REALTIME_WS",
    notePathPrefix: "MindDump/",
    fnsClientDeviceName: "",
    fnsAutoSyncOnHomeOpen: false,
    fnsAutoSyncOnEditorOpen: false,
    fnsPeriodicSyncIntervalSeconds: 0,
    multiFileFormat: "mindump-{date}.md",
    enableTagsInFrontmatter: false,
    useFixedTag: false,
    fixedTag: "",
  };
  const updateSettings = vi.fn();
  return {
    Native: {
      getSettings: vi.fn().mockResolvedValue({ ...defaultSettings }),
      updateSettings,
    },
  };
});

async function mount() {
  const target = document.createElement("div");
  document.body.appendChild(target);
  const { default: SyncSettings } = await import("./SyncSettings.svelte");
  const instance = new SyncSettings({ target, props: {} });
  await tick();
  return {
    target,
    instance,
    destroy: () => {
      instance.$destroy();
      target.remove();
    },
  };
}

describe("SyncSettings JSON import", () => {
  beforeEach(() => {
    document.body.innerHTML = "";
  });

  it("import button is disabled when textarea is empty", async () => {
    const { target, destroy } = await mount();
    const importBtn = Array.from(target.querySelectorAll("button")).find(
      (b) => b.textContent?.trim() === "导入并保存"
    );
    expect(importBtn).toBeTruthy();
    expect(importBtn!.hasAttribute("disabled")).toBe(true);
    destroy();
  });

  it("pastes valid JSON and calls Native.updateSettings with mapped fields", async () => {
    const { Native } = await import("../bridge/native");
    const { target, destroy } = await mount();

    const textarea = target.querySelector("textarea")!;
    const importBtn = Array.from(target.querySelectorAll("button")).find(
      (b) => b.textContent?.trim() === "导入并保存"
    )!;

    await fireEvent.input(textarea, {
      target: {
        value: JSON.stringify({
          api: "http://116.196.116.72:9000",
          apiToken: "eyJtoken",
          vault: "minddmp-test",
        }),
      },
    });
    await tick();

    expect(importBtn.hasAttribute("disabled")).toBe(false);

    await fireEvent.click(importBtn);
    await tick();
    await new Promise((r) => setTimeout(r, 0));

    expect(Native.updateSettings).toHaveBeenCalledTimes(1);
    const arg = (Native.updateSettings as any).mock.calls[0][0];
    expect(arg.fnsServerUrl).toBe("http://116.196.116.72:9000");
    expect(arg.fnsToken).toBe("eyJtoken");
    expect(arg.fnsVault).toBe("minddmp-test");
    destroy();
  });

  it("shows error when JSON is missing required apiToken field", async () => {
    const { target, destroy } = await mount();

    const textarea = target.querySelector("textarea")!;
    const importBtn = Array.from(target.querySelectorAll("button")).find(
      (b) => b.textContent?.trim() === "导入并保存"
    )!;

    await fireEvent.input(textarea, {
      target: { value: JSON.stringify({ api: "http://x.com", vault: "v" }) },
    });
    await tick();

    await fireEvent.click(importBtn);
    await tick();

    const feedback = target.querySelector("p.text-green-600, p.text-red-500");
    expect(feedback).toBeTruthy();
    expect(feedback!.textContent).toContain("缺少");
    destroy();
  });

  it("shows error when JSON is malformed", async () => {
    const { target, destroy } = await mount();

    const textarea = target.querySelector("textarea")!;
    const importBtn = Array.from(target.querySelectorAll("button")).find(
      (b) => b.textContent?.trim() === "导入并保存"
    )!;

    await fireEvent.input(textarea, {
      target: { value: "not valid json at all" },
    });
    await tick();

    await fireEvent.click(importBtn);
    await tick();

    const feedback = target.querySelector("p.text-red-500");
    expect(feedback).toBeTruthy();
    expect(feedback!.textContent).toContain("导入失败");
    destroy();
  });
});
