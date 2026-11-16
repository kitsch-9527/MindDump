import { describe, expect, it } from "vitest";
import { dateHeaderLabel, filterCapsules, groupHomeSections } from "./grouping";
import type { CapsuleListItemJson } from "../bridge/native";

/** D-10：📌置顶独立分组置顶显示 → 今天 → 昨天 → 更早；搜索/筛选叠加 AND。 */
function item(partial: Partial<CapsuleListItemJson> & { id: string }): CapsuleListItemJson {
  return {
    content: "",
    capsuleType: "BLUE",
    contentMode: "NOTE",
    inputMethod: "manual",
    source: "",
    attributionSource: null,
    createdAt: 0,
    updatedAt: 0,
    isPinned: false,
    isFavorite: false,
    tags: [],
    relatedCapsuleId: null,
    todoTotalCount: 0,
    todoCompletedCount: 0,
    mediaCount: 0,
    firstMediaUri: null,
    hasVoice: false,
    ...partial,
  };
}

const TODAY = "2026-05-13";
const YESTERDAY = "2026-05-12";

describe("groupHomeSections", () => {
  it("puts pinned items in their own leading section regardless of date", () => {
    const sections = groupHomeSections([
      { date: TODAY, capsules: [item({ id: "a", isPinned: true }), item({ id: "c" })] },
      { date: YESTERDAY, capsules: [item({ id: "b" })] },
    ]);
    expect(sections[0].kind).toBe("pinned");
    expect(sections[0].items?.map((i) => i.id)).toEqual(["a"]);
    expect(sections.slice(1).map((s) => s.date)).toEqual([TODAY, YESTERDAY]);
    // 置顶项从原日期组移除
    expect(sections[1].items?.map((i) => i.id)).toEqual(["c"]);
  });

  it("keeps unloaded groups (null capsules) as date sections without losing them", () => {
    const sections = groupHomeSections([
      { date: TODAY, capsules: null },
      { date: YESTERDAY, capsules: [item({ id: "b", isPinned: true })] },
    ]);
    expect(sections[0].kind).toBe("pinned");
    expect(sections[1].date).toBe(TODAY);
    expect(sections[1].items).toBeNull();
  });

  it("orders date groups by date desc and items by updatedAt desc", () => {
    const sections = groupHomeSections([
      { date: YESTERDAY, capsules: [] },
      { date: TODAY, capsules: [item({ id: "old", updatedAt: 100 }), item({ id: "new", updatedAt: 200 })] },
    ]);
    expect(sections.map((s) => s.date)).toEqual([TODAY, YESTERDAY]);
    expect(sections[0].items?.map((i) => i.id)).toEqual(["new", "old"]);
  });

  it("emits no pinned section when nothing pinned", () => {
    const sections = groupHomeSections([{ date: TODAY, capsules: [item({ id: "c" })] }]);
    expect(sections.map((s) => s.kind)).toEqual(["date"]);
  });
});

describe("dateHeaderLabel", () => {
  it("labels today and yesterday in chinese", () => {
    expect(dateHeaderLabel(TODAY, TODAY)).toBe("今天");
    expect(dateHeaderLabel(YESTERDAY, TODAY)).toBe("昨天");
  });

  it("falls back to localized date for older days", () => {
    expect(dateHeaderLabel("2026-05-10", TODAY)).toMatch(/05-10|5月10日/);
  });
});

describe("filterCapsules", () => {
  const items = [
    item({ id: "1", capsuleType: "RED", content: "买3个鸡蛋" }),
    item({ id: "2", capsuleType: "ORANGE", content: "周五采购清单" }),
    item({ id: "3", capsuleType: "BLUE", content: "确认方案", tags: ["work"] }),
  ];

  it("filters by type", () => {
    expect(filterCapsules(items, { type: "ORANGE" }).map((i) => i.id)).toEqual(["2"]);
  });

  it("filters by search hit ids when provided", () => {
    expect(filterCapsules(items, { hitIds: ["2", "3"] }).map((i) => i.id)).toEqual(["2", "3"]);
  });

  it("combines type, hits and text query with AND", () => {
    const out = filterCapsules(items, { type: "BLUE", hitIds: ["1", "3"], query: "确认" });
    expect(out.map((i) => i.id)).toEqual(["3"]);
  });

  it("matches text against content and tags case-insensitively", () => {
    expect(filterCapsules(items, { query: "WORK" }).map((i) => i.id)).toEqual(["3"]);
    expect(filterCapsules(items, { query: "鸡蛋" }).map((i) => i.id)).toEqual(["1"]);
  });

  it("no filters returns everything", () => {
    expect(filterCapsules(items, {})).toHaveLength(3);
  });
});
