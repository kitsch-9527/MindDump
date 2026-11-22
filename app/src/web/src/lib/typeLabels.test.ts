import { describe, expect, it } from "vitest";
import { CAPSULE_TYPES, colorVarOf, inkVarOf, labelOf } from "./typeLabels";

/** 15 §4.4：色名英文永不上 UI —— 全部中文语义名 + 色点。 */
describe("typeLabels", () => {
  it("defines filter order ALL→五色 with chinese labels", () => {
    expect(CAPSULE_TYPES.map((t) => t.value)).toEqual(["ALL", "RED", "ORANGE", "YELLOW", "GREEN", "BLUE"]);
    expect(CAPSULE_TYPES.map((t) => t.label)).toEqual(["全部", "重要", "待办", "灵感", "会议", "笔记"]);
  });

  it("maps every persisted type to a chinese label", () => {
    expect(labelOf("RED")).toBe("重要");
    expect(labelOf("ORANGE")).toBe("待办");
    expect(labelOf("YELLOW")).toBe("灵感");
    expect(labelOf("GREEN")).toBe("会议");
    expect(labelOf("BLUE")).toBe("笔记");
    expect(labelOf("UNKNOWN")).toBe("笔记"); // 回默认语义
  });

  it("maps types to token color vars (no raw hex in components)", () => {
    expect(colorVarOf("RED")).toBe("var(--md-red)");
    expect(colorVarOf("ORANGE")).toBe("var(--md-orange)");
    expect(colorVarOf("YELLOW")).toBe("var(--md-yellow)");
    expect(colorVarOf("GREEN")).toBe("var(--md-green)");
    expect(colorVarOf("BLUE")).toBe("var(--md-blue)");
    expect(colorVarOf("ALL")).toBe("var(--md-blue)");
  });

  it("maps types to semantic ink vars (08 号 T1.8：选中态墨色随类型，深浅由 token 层切换)", () => {
    expect(inkVarOf("RED")).toBe("var(--cap-red-ink)");
    expect(inkVarOf("ORANGE")).toBe("var(--cap-orange-ink)");
    expect(inkVarOf("YELLOW")).toBe("var(--cap-yellow-ink)");
    expect(inkVarOf("GREEN")).toBe("var(--cap-green-ink)");
    expect(inkVarOf("BLUE")).toBe("var(--cap-blue-ink)");
    expect(inkVarOf("ALL")).toBe("var(--cap-blue-ink)");
    expect(inkVarOf("UNKNOWN")).toBe("var(--cap-blue-ink)");
  });
});
