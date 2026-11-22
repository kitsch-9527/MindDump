import { beforeEach, describe, expect, it, vi } from "vitest";

// 同 addTodo 测试：mock 掉依赖 window 的 native.ts，编辑器 store 才可单测。
vi.mock("../bridge/native", () => ({
  Native: {
    on: vi.fn(() => () => {}),
    getCapsule: vi.fn(async () => null),
    saveCapsule: vi.fn(async () => ({ id: "c1" })),
  },
}));

import { Native } from "../bridge/native";
import {
  flushSaveNow,
  lastSavedAt,
  loadCapsule,
  markdown,
  resetEditor,
  saveError,
} from "./editorStore";

function baseCapsule() {
  return { id: "c1", content: "", capsuleType: "BLUE", todoItems: [], mediaItems: [] };
}

async function seedCapsule() {
  vi.mocked(Native.getCapsule).mockResolvedValue(baseCapsule() as any);
  await loadCapsule("c1");
}

const flush = () => new Promise((r) => setTimeout(r, 0));

function $lastSavedAt() {
  let out: number | null = null;
  lastSavedAt.subscribe((v) => (out = v))();
  return out;
}

function $saveError() {
  let out: string | null = null;
  saveError.subscribe((v) => (out = v))();
  return out;
}

describe("editorStore · lastSavedAt（08 号 T2.2 保存状态行数据源）", () => {
  beforeEach(async () => {
    vi.clearAllMocks();
    resetEditor();
    vi.mocked(Native.saveCapsule).mockResolvedValue({ id: "c1" });
    await seedCapsule();
  });

  it("persistNow 成功写 lastSavedAt", async () => {
    expect($lastSavedAt()).toBeNull();
    markdown.set("第一条");
    flushSaveNow();
    await flush();

    expect(Native.saveCapsule).toHaveBeenCalled();
    expect($lastSavedAt()).toBeGreaterThan(0);
    expect($saveError()).toBeNull();
  });

  it("persistNow 失败不写 lastSavedAt，saveError 置位", async () => {
    vi.mocked(Native.saveCapsule).mockRejectedValue(new Error("disk_full"));
    markdown.set("第二条");
    flushSaveNow();
    await flush();

    expect($lastSavedAt()).toBeNull();
    expect($saveError()).toContain("disk_full");
  });

  it("快照去重跳过保存时不刷新时间戳", async () => {
    markdown.set("第三条");
    flushSaveNow();
    await flush();
    const first = $lastSavedAt();
    expect(first).toBeGreaterThan(0);

    // 内容未变 → 去重跳过 → lastSavedAt 保持第一次的值
    flushSaveNow();
    await flush();
    expect($lastSavedAt()).toBe(first);
  });

  it("loadCapsule 重置 lastSavedAt（切换胶囊不串上一条的已保存）", async () => {
    markdown.set("第四条");
    flushSaveNow();
    await flush();
    expect($lastSavedAt()).toBeGreaterThan(0);

    vi.mocked(Native.getCapsule).mockResolvedValue({
      ...baseCapsule(),
      id: "c2",
      content: "另一条",
    } as any);
    await loadCapsule("c2");
    expect($lastSavedAt()).toBeNull();
  });

  it("resetEditor 清空 lastSavedAt", async () => {
    markdown.set("第五条");
    flushSaveNow();
    await flush();
    expect($lastSavedAt()).toBeGreaterThan(0);

    resetEditor();
    expect($lastSavedAt()).toBeNull();
  });
});
