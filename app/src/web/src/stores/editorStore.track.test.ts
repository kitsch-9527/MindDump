import { beforeEach, describe, expect, it, vi } from "vitest";

// native.ts 顶层向 window 注入回调（node 测试环境无 window）——整体 mock 掉，编辑器 store 才可单测。
vi.mock("../bridge/native", () => ({
  Native: {
    on: vi.fn(() => () => {}),
    getCapsule: vi.fn(async () => null),
    saveCapsule: vi.fn(async () => ({ id: "c1" })),
  },
}));

import { get } from "svelte/store";
import { Native } from "../bridge/native";
import {
  addTodo,
  capsuleType,
  flushSaveNow,
  flushTrackText,
  loadCapsule,
  markdown,
  removeTodo,
  reorderTodos,
  resetEditor,
  todoItems,
  toggleTodo,
  updateTodoText,
} from "./editorStore";

function capsule(content: string, type = "ORANGE") {
  return { id: "c1", content, capsuleType: type, contentMode: "NOTE", mediaItems: [], todoItems: [] };
}

async function seed(content = "", type = "ORANGE") {
  vi.mocked(Native.getCapsule).mockResolvedValue(capsule(content, type) as any);
  await loadCapsule("c1");
}

const flush = () => new Promise((r) => setTimeout(r, 0));

/** 轨卡的可读快照：`[x]已勾文本` / `[ ]未勾文本` / `<空占位>`。 */
function track(): string[] {
  return get(todoItems).map((r) => (r.local ? "<空占位>" : `[${r.completed ? "x" : " "}]${r.text}`));
}

function lastSave(): any {
  return vi.mocked(Native.saveCapsule).mock.calls.at(-1)?.[0];
}

const BODY = "周末\n\n- [ ] 买牛奶\n- [x] 回邮件";

describe("editorStore · 待办轨是正文的派生视图（25 号 X5）", () => {
  beforeEach(async () => {
    resetEditor();
    vi.clearAllMocks();
    vi.mocked(Native.saveCapsule).mockResolvedValue({ id: "c1" });
  });

  it("轨 = 正文里的任务行，正文一变轨立刻跟着变", async () => {
    await seed(BODY);
    expect(track()).toEqual(["[ ]买牛奶", "[x]回邮件"]);
    markdown.set("周末\n\n- [x] 买牛奶");
    expect(track()).toEqual(["[x]买牛奶"]);
    markdown.set("没有任务行了");
    expect(track()).toEqual([]);
  });

  it("只有 ORANGE 胶囊有待办；切到别的类型轨消失（X9）", async () => {
    await seed(BODY, "BLUE");
    expect(track()).toEqual([]);
    await seed(BODY);
    capsuleType.set("BLUE");
    expect(track()).toEqual([]);
    capsuleType.set("ORANGE");
    expect(track()).toEqual(["[ ]买牛奶", "[x]回邮件"]);
  });

  it("轨卡勾选直接改正文的标记，不走任何待办专用 RPC", async () => {
    await seed(BODY);
    await toggleTodo(0);
    expect(get(markdown)).toBe("周末\n\n- [x] 买牛奶\n- [x] 回邮件");
    expect(track()).toEqual(["[x]买牛奶", "[x]回邮件"]);
    await toggleTodo(0);
    expect(get(markdown)).toBe(BODY);
  });

  it("点「添加待办」只出一个本地占位行：不改正文、不保存；同屏只有一个", async () => {
    await seed(BODY);
    await addTodo("");
    await addTodo("");
    expect(track()).toEqual(["[ ]买牛奶", "[x]回邮件", "<空占位>"]);
    expect(get(markdown)).toBe(BODY);
    flushSaveNow();
    await flush();
    expect(Native.saveCapsule).not.toHaveBeenCalled();
  });

  it("占位行输入首字后晋升为正文末尾的任务行", async () => {
    await seed(BODY);
    await addTodo("");
    await updateTodoText(2, "新任务");
    expect(get(markdown)).toBe("周末\n\n- [ ] 买牛奶\n- [x] 回邮件\n- [ ] 新任务");
    expect(track()).toEqual(["[ ]买牛奶", "[x]回邮件", "[ ]新任务"]);
    flushTrackText();
    expect(get(markdown)).toBe("周末\n\n- [ ] 买牛奶\n- [x] 回邮件\n- [ ] 新任务");
  });

  it("占位行清空后回到占位态，正文不变", async () => {
    await seed(BODY);
    await addTodo("");
    await updateTodoText(2, "   ");
    expect(get(markdown)).toBe(BODY);
    expect(track()).toEqual(["[ ]买牛奶", "[x]回邮件", "<空占位>"]);
  });

  it("轨卡改文字：先本地显示，回写后正文这一行的标记与格式不变", async () => {
    await seed("  * [x]   旧文本");
    await updateTodoText(0, "新文本");
    expect(track()).toEqual(["[x]新文本"]);
    expect(get(markdown)).toBe("  * [x]   旧文本"); // 还没回写
    flushTrackText();
    expect(get(markdown)).toBe("  * [x]   新文本");
  });

  it("轨卡把文本清空：不改正文，这一笔回写被放弃", async () => {
    await seed(BODY);
    await updateTodoText(0, "   ");
    expect(track()[0].trim()).toBe("[ ]");
    flushTrackText();
    expect(get(markdown)).toBe(BODY);
    expect(track()[0]).toBe("[ ]买牛奶");
  });

  it("轨卡删行 = 删掉正文里那条任务行", async () => {
    await seed(BODY);
    await removeTodo(0);
    expect(get(markdown)).toBe("周末\n\n- [x] 回邮件");
    await removeTodo(0);
    expect(get(markdown)).toBe("周末\n"); // 只删那一行，前面的空行保留
  });

  it("拖拽排序移动正文里的任务行", async () => {
    await seed("前\n- [ ] a\n中\n- [ ] b\n后");
    await reorderTodos(0, 1);
    expect(get(markdown)).toBe("前\n中\n- [ ] b\n- [ ] a\n后");
  });

  it("占位行不参与拖拽", async () => {
    await seed(BODY);
    await addTodo("");
    await reorderTodos(0, 2);
    expect(get(markdown)).toBe(BODY);
  });

  it("保存只发正文并带基线，不再发 todoItems", async () => {
    await seed(BODY);
    await toggleTodo(0);
    flushSaveNow();
    await flush();
    const payload = lastSave();
    expect(payload.content).toBe("周末\n\n- [x] 买牛奶\n- [x] 回邮件");
    expect(payload.baseContent).toBe(BODY);
    expect(payload.todoItems).toBeUndefined();
  });
});
