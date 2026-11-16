import { describe, expect, it } from "vitest";
import { countTodoLines, extractTodoLines, isTodoLine, toggleTodoLine } from "./todomd";

/** D-12：`- [ ] ` 任务行直录双轨 —— ORANGE 解析落 todo_items，其余保留 Markdown。 */
describe("todomd", () => {
  it("detects task lines", () => {
    expect(isTodoLine("- [ ] 买牛奶")).toBe(true);
    expect(isTodoLine("- [x] 已完成")).toBe(true);
    expect(isTodoLine("普通文本")).toBe(false);
    expect(isTodoLine("- 普通列表项")).toBe(false);
  });

  it("extracts todos with done state and order", () => {
    const md = "# 清单\n- [ ] 买牛奶\n- [x] 取快递\n普通行";
    const todos = extractTodoLines(md);
    expect(todos).toEqual([
      { line: 1, text: "买牛奶", done: false },
      { line: 2, text: "取快递", done: true },
    ]);
  });

  it("toggles a task line preserving marker style", () => {
    expect(toggleTodoLine("- [ ] 买牛奶")).toBe("- [x] 买牛奶");
    expect(toggleTodoLine("- [x] 已完成")).toBe("- [ ] 已完成");
    expect(toggleTodoLine("普通行")).toBe("普通行");
  });

  it("counts todos for card progress", () => {
    const md = "- [ ] a\n- [x] b\n- [ ] c";
    expect(countTodoLines(md)).toEqual({ total: 3, done: 1 });
    expect(countTodoLines("无任务")).toEqual({ total: 0, done: 0 });
  });
});
