import { beforeEach, describe, expect, it, vi } from "vitest";

vi.mock("../bridge/native", () => ({
  Native: {
    on: vi.fn(() => () => {}),
    getCapsule: vi.fn(async () => null),
    saveCapsule: vi.fn(async () => ({ id: "c1" })),
  },
}));

import { get } from "svelte/store";
import { Native } from "../bridge/native";
import { flushSaveNow, loadCapsule, markdown, resetEditor, saveError, saving } from "./editorStore";

const flush = () => new Promise((r) => setTimeout(r, 0));

function saveCapsuleCalls(): any[] {
  return vi.mocked(Native.saveCapsule).mock.calls.map((c) => c[0] as any);
}

const BASE = "周末\n- [ ] 买牛奶";
const TOGGLED = "周末\n- [x] 买牛奶";

function capsuleOf(content: string) {
  return { id: "c1", content, capsuleType: "ORANGE", contentMode: "NOTE", mediaItems: [], todoItems: [] } as any;
}

/** 模拟原生：库内正文在 getCapsule / saveCapsule 两个 RPC 里看到的是同一个值。 */
let serverContent = BASE;

// store 在模块初始化时订阅 dataChanged：在任何 clearAllMocks 之前把回调抓出来
const dataChangedHandler = (() => {
  const register = vi.mocked(Native.on).mock.calls.find((c) => c[0] === "dataChanged");
  if (!register) throw new Error("store 没有订阅 dataChanged");
  return register[1] as (payload: any) => void;
})();

function emitDataChanged(payload: any) {
  dataChangedHandler(payload);
}

describe("editorStore · 带基线保存与外部变更回流（25 号 X6 / X7）", () => {
  beforeEach(async () => {
    resetEditor();
    await flush(); // 等上一个用例收尾时触发的在途保存结束，别把它的调用记进本用例
    vi.clearAllMocks();
    serverContent = BASE;
    vi.mocked(Native.getCapsule).mockImplementation(async () => capsuleOf(serverContent));
    vi.mocked(Native.saveCapsule).mockImplementation(async (payload: any) => {
      if (payload.baseContent !== serverContent) throw new Error("conflict_capsule_updated");
      serverContent = payload.content;
      return { id: "c1" };
    });
    await loadCapsule("c1");
  });

  it("没有改动就不保存（G6）", async () => {
    flushSaveNow();
    await flush();
    expect(Native.saveCapsule).not.toHaveBeenCalled();
  });

  it("保存带上次同步的正文作基线；成功后基线推进", async () => {
    markdown.set(`${BASE}\n我加的一行`);
    flushSaveNow();
    await flush();
    expect(saveCapsuleCalls().at(-1)?.baseContent).toBe(BASE);

    markdown.set(`${BASE}\n我加的两行`);
    flushSaveNow();
    await flush();
    expect(saveCapsuleCalls().at(-1)?.baseContent).toBe(`${BASE}\n我加的一行`);
  });

  it("保存冲突（库内正文已被勾选）→ 合并标记后以最新正文为基线重试，勾选不被覆盖", async () => {
    markdown.set(`${BASE}\n我在写`); // 本地脏
    serverContent = TOGGLED; // 别处（侧边栏）勾掉了这一条

    flushSaveNow();
    await flush();

    expect(saveCapsuleCalls().map((p) => p.content)).toEqual([
      `${BASE}\n我在写`, // 第一笔：基线已旧，被拒
      `${TOGGLED}\n我在写`, // 合并后重试：勾选保留，本地输入也保留
    ]);
    expect(saveCapsuleCalls()[1].baseContent).toBe(TOGGLED);
    expect(get(saveError)).toBeNull();
    expect(serverContent).toBe(`${TOGGLED}\n我在写`);
  });

  it("保存冲突且外部有非标记改动 → 保留本地编辑并报冲突，不盲写（C3）", async () => {
    markdown.set(`${BASE}\n我在写`);
    serverContent = "周末\n- [x] 买牛奶\n别处加的一行";

    flushSaveNow();
    await flush();

    expect(Native.saveCapsule).toHaveBeenCalledTimes(1);
    expect(get(saveError)).toBe("conflict_capsule_updated");
    expect(get(markdown)).toBe(`${BASE}\n我在写`);
    expect(serverContent).toBe("周末\n- [x] 买牛奶\n别处加的一行");
  });

  it("外部变更回流 · 编辑器干净 → 直接重载", async () => {
    serverContent = TOGGLED;
    emitDataChanged({ reason: "todo", capsuleIds: ["c1"] });
    await flush();
    expect(get(markdown)).toBe(TOGGLED);
    expect(Native.saveCapsule).not.toHaveBeenCalled();
  });

  it("外部变更回流 · 编辑器脏且外部只差标记 → 合并到本地，随后以外部正文为基线保存", async () => {
    markdown.set(`${BASE}\n我在写`);
    serverContent = TOGGLED;

    emitDataChanged({ reason: "todo", capsuleIds: ["c1"] });
    await flush();
    expect(get(markdown)).toBe(`${TOGGLED}\n我在写`);

    flushSaveNow();
    await flush();
    expect(saveCapsuleCalls().at(-1)?.baseContent).toBe(TOGGLED);
    expect(serverContent).toBe(`${TOGGLED}\n我在写`);
  });

  it("外部变更回流 · 脏且外部有其他改动 → 保留本地并提示冲突", async () => {
    markdown.set(`${BASE}\n我在写`);
    serverContent = "周末\n- [x] 买牛奶\n别处加的一行";
    emitDataChanged({ reason: "save", capsuleIds: ["c1"] });
    await flush();
    expect(get(markdown)).toBe(`${BASE}\n我在写`);
    expect(get(saveError)).toBe("conflict_capsule_updated");
  });

  it("与当前胶囊无关的事件、以及自己保存的回声，都不触发重载", async () => {
    const loaded = vi.mocked(Native.getCapsule).mock.calls.length; // loadCapsule 那一次
    emitDataChanged({ reason: "save", capsuleIds: ["c9"] });
    await flush();
    expect(vi.mocked(Native.getCapsule).mock.calls.length).toBe(loaded);

    markdown.set(`${BASE}\n新内容`);
    flushSaveNow();
    await flush();
    const before = vi.mocked(Native.getCapsule).mock.calls.length;
    emitDataChanged({ reason: "save", capsuleIds: ["c1"] }); // 自己刚保存的内容回流
    await flush();
    expect(get(markdown)).toBe(`${BASE}\n新内容`);
    expect(vi.mocked(Native.getCapsule).mock.calls.length).toBe(before + 1);
    expect(Native.saveCapsule).toHaveBeenCalledTimes(1);
  });

  it("保存失败时 saving 落回、错误可见，可点重试", async () => {
    vi.mocked(Native.saveCapsule).mockRejectedValueOnce(new Error("disk_full"));
    markdown.set(`${BASE}\n新内容`);
    flushSaveNow();
    await flush();
    expect(get(saving)).toBe(false);
    expect(get(saveError)).toBe("disk_full");

    flushSaveNow();
    await flush();
    expect(get(saveError)).toBeNull();
  });
});
