import { describe, expect, it } from "vitest";
import { escapeHtml, highlightText } from "./highlight";

/** D-10：搜索命中关键词高亮（安全转义 + <mark>）。 */
describe("highlightText", () => {
  it("escapes html before marking", () => {
    expect(escapeHtml("<b>&x</b>")).toBe("&lt;b&gt;&amp;x&lt;/b&gt;");
  });

  it("marks the first case-insensitive match", () => {
    expect(highlightText("确认胶囊列表方案", "确认")).toBe(
      "<mark>确认</mark>胶囊列表方案",
    );
  });

  it("marks all matches", () => {
    expect(highlightText("确认A再确认B", "确认")).toBe(
      "<mark>确认</mark>A再<mark>确认</mark>B",
    );
  });

  it("is case-insensitive and preserves original casing", () => {
    expect(highlightText("Meet at 3PM", "meet")).toBe("<mark>Meet</mark> at 3PM");
  });

  it("returns escaped text untouched when query empty or missing", () => {
    expect(highlightText("a<b>c", "")).toBe("a&lt;b&gt;c");
    expect(highlightText("abc", "zzz")).toBe("abc");
  });

  it("does not break on regex-special queries", () => {
    expect(highlightText("a(b)c", "(")).toBe("a<mark>(</mark>b)c");
  });
});
