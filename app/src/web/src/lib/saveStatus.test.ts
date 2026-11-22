import { describe, expect, it } from "vitest";
import { saveStatus } from "./saveStatus";

/**
 * 编辑页保存状态行三态派生（08 号 T2.2 / 设计稿 §4.5）：
 * 保存中 > 失败 > 已保存 > 空闲；常驻 18px 行，文案由本函数单源输出。
 */
describe("saveStatus · 三态判定", () => {
  it("saving 优先：保存中…", () => {
    expect(saveStatus(true, null, null)).toEqual({ state: "saving", text: "保存中…" });
  });

  it("saveError：失败文案（组件层负责点击重试）", () => {
    expect(saveStatus(false, "boom", null)).toEqual({ state: "error", text: "保存失败，点重试" });
    // 保存中 + 残留错误：新一轮保存进行中，失败态让位
    expect(saveStatus(true, "boom", null).state).toBe("saving");
  });

  it("lastSavedAt：已保存 HH:mm（本地时间补零）", () => {
    // 2026-11-27 09:05:00 本地时区
    const at = new Date(2026, 10, 27, 9, 5, 0).getTime();
    expect(saveStatus(false, null, at)).toEqual({ state: "saved", text: "已保存 09:05" });

    const at2 = new Date(2026, 10, 27, 21, 45, 0).getTime();
    expect(saveStatus(false, null, at2).text).toBe("已保存 21:45");
  });

  it("三无（未保存过）：空闲空文案（行高常驻 18px 防跳动）", () => {
    expect(saveStatus(false, null, null)).toEqual({ state: "idle", text: "" });
  });
});
