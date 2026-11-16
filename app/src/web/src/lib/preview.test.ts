import { describe, expect, it } from "vitest";
import { previewFromContent } from "./preview";

/**
 * α4（CC-2 修正）：预览文本去除 Markdown 符号但【保留数字与正文语义】。
 * 回归：旧正则 /[*#\-\d.]/g 把「3点开会」吃成「点开会」。
 */
describe("previewFromContent", () => {
  it("keeps digits and chinese text", () => {
    expect(previewFromContent("3点开会 记得带笔记本")).toBe("3点开会 记得带笔记本");
  });

  it("strips heading marks but keeps text", () => {
    expect(previewFromContent("## 标题\n正文")).toBe("标题 正文");
  });

  it("strips emphasis marks", () => {
    expect(previewFromContent("**加粗**和*斜体*和`代码`")).toBe("加粗和斜体和代码");
  });

  it("strips list markers and quotes", () => {
    expect(previewFromContent("- 第一项\n- 第二项\n> 引用")).toBe("第一项 第二项 引用");
  });

  it("strips images and links keeping label", () => {
    expect(previewFromContent("看![图片](/media/a.jpg)和[链接](https://x.com)")).toBe("看图片和链接");
  });

  it("keeps task text and drops checkbox marks", () => {
    expect(previewFromContent("- [ ] 买3个鸡蛋\n- [x] 已完成的事")).toBe("买3个鸡蛋 已完成的事");
  });

  it("collapses whitespace and truncates with ellipsis", () => {
    const long = "很长的内容".repeat(40);
    const out = previewFromContent(long, 20);
    expect(out.length).toBe(20 + 1);
    expect(out.endsWith("…")).toBe(true);
  });

  it("returns empty string for empty input", () => {
    expect(previewFromContent("")).toBe("");
    expect(previewFromContent("   \n  ")).toBe("");
  });
});
