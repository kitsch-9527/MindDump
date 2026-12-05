import { describe, expect, it } from "vitest";
import { VoiceDraftTracker, type VoiceDraftEditor } from "./voiceDraft";

/**
 * 语音流式暂存段跟踪器（语音流式转写一期 B4）：
 * partial 全量快照 replace「已锚前缀之后」的暂存段；final 权威覆盖；聚焦/降级/重锚守卫。
 * fake editor：闭包持有 markdown 字符串；setMarkdown 赋值；insertMarkdown 以 "\n" 追加；
 * isFocused/isEditing 可控；时钟注入（tracker 第三参 now）驱动暂挂超时用例。
 */
function makeEditor(initial = "") {
  const state = {
    markdown: initial,
    focused: false,
    editing: false,
    /** 非空时下一次 setMarkdown 写入被篡改的内容（模拟 vditor 序列化漂移），一次性。 */
    tampered: null as string | null,
  };
  const editor: VoiceDraftEditor = {
    getMarkdown: () => state.markdown,
    setMarkdown: (md: string) => {
      state.markdown = state.tampered !== null ? state.tampered : md;
      state.tampered = null;
    },
    insertMarkdown: (md: string) => {
      state.markdown = state.markdown ? `${state.markdown}\n${md}` : md;
    },
    isFocused: () => state.focused,
    isEditing: () => state.editing,
  };
  return { editor, state };
}

/** 注入可控时钟的 tracker（生产默认 Date.now）。 */
function makeTracker(editor: VoiceDraftEditor, clock = { now: 1_000 }) {
  return { tracker: new VoiceDraftTracker(() => editor, (t) => t, () => clock.now), clock };
}

describe("voiceDraft · applyPartial 锚定与 replace", () => {
  it("1a. 首 partial 锚定写入 prefix + '\\n\\n' + text", () => {
    const { editor } = makeEditor("旧内容");
    const tracker = new VoiceDraftTracker(() => editor);
    expect(tracker.applyPartial("段一")).toBe(true);
    expect(editor.getMarkdown()).toBe("旧内容\n\n段一");
    expect(tracker.hasDraft()).toBe(true);
  });

  it("1b. 首 partial 锚定：空前缀（空编辑器）直接写 text", () => {
    const { editor } = makeEditor("");
    const tracker = new VoiceDraftTracker(() => editor);
    expect(tracker.applyPartial("段一")).toBe(true);
    expect(editor.getMarkdown()).toBe("段一");
  });

  it("2. 第二个 partial replace 不重复（同文本幂等）", () => {
    const { editor } = makeEditor("旧内容");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    expect(tracker.applyPartial("段一二")).toBe(true);
    expect(editor.getMarkdown()).toBe("旧内容\n\n段一二");
    // 定稿前可能有一条 text 相同的 partial：replace 语义天然幂等
    expect(tracker.applyPartial("段一二")).toBe(true);
    expect(editor.getMarkdown()).toBe("旧内容\n\n段一二");
  });

  it("3. 编辑器聚焦时跳过写入返回 false（setValue 会重置光标，只留 strip 显示）", () => {
    const { editor, state } = makeEditor("旧内容");
    const tracker = new VoiceDraftTracker(() => editor);
    state.focused = true;
    expect(tracker.applyPartial("段一")).toBe(false);
    expect(editor.getMarkdown()).toBe("旧内容");
    expect(tracker.hasDraft()).toBe(false);
  });

  it("4. 空文本跳过返回 false", () => {
    const { editor } = makeEditor("旧内容");
    const tracker = new VoiceDraftTracker(() => editor);
    expect(tracker.applyPartial("")).toBe(false);
    expect(editor.getMarkdown()).toBe("旧内容");
    expect(tracker.hasDraft()).toBe(false);
  });

  it("5. 前缀区被改但暂存段尾仍在 → endsWith 剥段重锚，replace 且用户新输入不丢失", () => {
    const { editor, state } = makeEditor("旧\n\n段一");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    // 用户删掉旧前缀换成手打「新增」（暂存段尾还在）→ current 不以旧前缀开头、以 lastApplied 结尾
    state.markdown = "新增\n\n段一";
    expect(tracker.applyPartial("段一二")).toBe(true);
    // 剥段后以「新增」为新前缀：用户输入保留，暂存段被最新快照替换
    expect(editor.getMarkdown()).toBe("新增\n\n段一二");
  });
});

describe("voiceDraft · applyPartial 重锚与降级", () => {
  it("6a. 用户删掉暂存段（连同前缀，删空内容）→ 重锚追加", () => {
    const { editor, state } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    // 用户把内容删空（前缀也不在了，暂存段尾也不在）→ 以空内容重锚后追加
    state.markdown = "";
    expect(tracker.applyPartial("段一二")).toBe(true);
    expect(editor.getMarkdown()).toBe("段一二");
  });

  it("6b. 用户删掉暂存段后手打内容 → 重锚追加，手打内容保留在前缀", () => {
    const { editor, state } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    state.markdown = "手打";
    expect(tracker.applyPartial("段一二")).toBe(true);
    expect(editor.getMarkdown()).toBe("手打\n\n段一二");
  });

  it("6c. 用户只删暂存段（前缀完好）→ 正常 replace 重写暂存段（同样正确）", () => {
    const { editor, state } = makeEditor("旧\n\n段一");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    state.markdown = "旧";
    expect(tracker.applyPartial("段一二")).toBe(true);
    expect(editor.getMarkdown()).toBe("旧\n\n段一二");
  });

  it("7. 重锚 3 次 → degraded：当次起 partial 返回 false 且不再写", () => {
    const { editor, state } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    state.markdown = "X\n\n段一";
    expect(tracker.applyPartial("段一二")).toBe(true); // 重锚 1
    state.markdown = "Y\n\n段一二";
    expect(tracker.applyPartial("段一二三")).toBe(true); // 重锚 2
    state.markdown = "Z\n\n段一二三";
    expect(tracker.applyPartial("段四")).toBe(false); // 重锚 3 → degraded，本次不写
    expect(editor.getMarkdown()).toBe("Z\n\n段一二三");
    expect(tracker.applyPartial("段五")).toBe(false); // 降级后恒 false
    expect(editor.getMarkdown()).toBe("Z\n\n段一二三");
  });

  it("7b. 重锚计数为连续语义：非重锚成功写入即清零，间歇打字不误降级", () => {
    const { editor, state } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    // 连续重锚 2 次（写入仍成功）
    state.markdown = "X\n\n段一";
    expect(tracker.applyPartial("段一二")).toBe(true);
    state.markdown = "Y\n\n段一二";
    expect(tracker.applyPartial("段一二三")).toBe(true);
    // 一次正常 replace（前缀完好）成功 → 连续计数清零
    expect(tracker.applyPartial("段一二三四")).toBe(true);
    expect(editor.getMarkdown()).toBe("Y\n\n段一二三四");
    // 再连续重锚 2 次：仍不降级
    state.markdown = "Z\n\n段一二三四";
    expect(tracker.applyPartial("段五")).toBe(true);
    state.markdown = "W\n\n段五";
    expect(tracker.applyPartial("段五六")).toBe(true);
    expect(editor.getMarkdown()).toBe("W\n\n段五六");
    // 第 3 次连续重锚才降级
    state.markdown = "V\n\n段五六";
    expect(tracker.applyPartial("段七")).toBe(false);
    expect(editor.getMarkdown()).toBe("V\n\n段五六");
    expect(tracker.applyPartial("段八")).toBe(false);
  });

  it("8. 回读漂移（setMarkdown 后读回不一致）→ degraded 兜底", () => {
    const { editor, state } = makeEditor("旧内容");
    const tracker = new VoiceDraftTracker(() => editor);
    state.tampered = "漂移内容"; // 模拟 vditor 序列化把写入内容规整掉
    expect(tracker.applyPartial("段一")).toBe(false);
    expect(editor.getMarkdown()).toBe("漂移内容");
    expect(tracker.applyPartial("段二")).toBe(false); // 降级后不再写
    expect(editor.getMarkdown()).toBe("漂移内容");
  });
});

describe("voiceDraft · applyFinal 权威定稿", () => {
  it("9. 前缀完好 → 权威覆盖暂存段 + 状态清空（可重新锚定）", () => {
    const { editor } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    expect(tracker.applyFinal("定稿")).toBe(true);
    expect(editor.getMarkdown()).toBe("旧\n\n定稿");
    expect(tracker.hasDraft()).toBe(false);
    // 状态已清空：新 partial 以当前内容重新锚定
    expect(tracker.applyPartial("新段")).toBe(true);
    expect(editor.getMarkdown()).toBe("旧\n\n定稿\n\n新段");
  });

  it("10a. 无草稿 → insertMarkdown 回落追加（尾带 \\n）", () => {
    const { editor } = makeEditor("已有");
    const tracker = new VoiceDraftTracker(() => editor);
    expect(tracker.hasDraft()).toBe(false);
    expect(tracker.applyFinal("定稿")).toBe(true);
    expect(editor.getMarkdown()).toBe("已有\n定稿\n");
  });

  it("10b. 空文本 final / 无 editor → clear + false", () => {
    const { editor } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    expect(tracker.applyFinal("  ")).toBe(false);
    expect(tracker.hasDraft()).toBe(false);
    expect(editor.getMarkdown()).toBe("旧\n\n段一"); // 内容不受影响

    const missing = new VoiceDraftTracker(() => null);
    expect(missing.applyFinal("定稿")).toBe(false);
    expect(missing.hasDraft()).toBe(false);
  });

  it("11. final 时 isEditing 且前缀破坏 → 暂挂；停歇后 flush 落入；超 5s 丢弃", () => {
    const { editor, state } = makeEditor("旧");
    const { tracker, clock } = makeTracker(editor);
    clock.now = 1_000;
    tracker.applyPartial("段一");
    // 用户正在输入且把前缀改没了 → 暂挂，不落编辑器
    state.editing = true;
    state.markdown = "手写";
    expect(tracker.applyFinal("定稿")).toBe(false);
    expect(editor.getMarkdown()).toBe("手写");
    // 仍在输入：flush 不落
    tracker.flushPendingFinal();
    expect(editor.getMarkdown()).toBe("手写");
    // 用户停歇（5s 内）→ flush 落入
    clock.now = 5_000;
    state.editing = false;
    tracker.flushPendingFinal();
    expect(editor.getMarkdown()).toBe("手写\n定稿\n");

    // 超 5s 的暂挂被丢弃（strip 文本仍在，不写编辑器）
    clock.now = 10_000;
    state.editing = true;
    expect(tracker.applyFinal("定稿2")).toBe(false); // 无草稿 + isEditing → 暂挂
    clock.now = 16_000;
    state.editing = false;
    tracker.flushPendingFinal();
    expect(editor.getMarkdown()).toBe("手写\n定稿\n");
  });

  it("11b. flushPendingFinal 返回值：暂挂落入 true；无暂挂/仍输入/超时丢弃 false", () => {
    const { editor, state } = makeEditor("旧");
    const { tracker, clock } = makeTracker(editor);
    clock.now = 1_000;
    expect(tracker.flushPendingFinal()).toBe(false); // 无暂挂
    // 暂挂（前缀破坏 + isEditing）：applyFinal 返回 false
    tracker.applyPartial("段一");
    state.editing = true;
    state.markdown = "手写";
    expect(tracker.applyFinal("定稿")).toBe(false);
    // 仍在输入：flush 返回 false 且不落
    expect(tracker.flushPendingFinal()).toBe(false);
    expect(editor.getMarkdown()).toBe("手写");
    // 停歇：落入返回 true（Capture 据此置 voiceContributed）
    state.editing = false;
    expect(tracker.flushPendingFinal()).toBe(true);
    expect(editor.getMarkdown()).toBe("手写\n定稿\n");
    // 已落入，无暂挂
    expect(tracker.flushPendingFinal()).toBe(false);
    // 超时丢弃：返回 false 且不落
    clock.now = 10_000;
    state.editing = true;
    expect(tracker.applyFinal("定稿2")).toBe(false);
    clock.now = 16_000;
    state.editing = false;
    expect(tracker.flushPendingFinal()).toBe(false);
    expect(editor.getMarkdown()).toBe("手写\n定稿\n");
  });

  it("12. transformFinal 钩子生效：final 走精修文本，partial 保持原始", () => {
    const { editor } = makeEditor("");
    const tracker = new VoiceDraftTracker(() => editor, (t) => `[润色]${t}`);
    tracker.applyPartial("段一");
    expect(editor.getMarkdown()).toBe("段一"); // partial 永远原始
    expect(tracker.applyFinal("定稿")).toBe(true);
    expect(editor.getMarkdown()).toBe("[润色]定稿"); // final 经 transform
  });
});

describe("voiceDraft · clear 重置", () => {
  it("13. degraded 后 clear 可重新工作", () => {
    const { editor, state } = makeEditor("旧内容");
    const tracker = new VoiceDraftTracker(() => editor);
    state.tampered = "漂移";
    tracker.applyPartial("段一"); // 回读漂移 → degraded
    expect(tracker.applyPartial("段二")).toBe(false);
    tracker.clear();
    expect(tracker.hasDraft()).toBe(false);
    // 重置后重新锚定当前内容正常写入
    expect(tracker.applyPartial("新段")).toBe(true);
    expect(editor.getMarkdown()).toBe("漂移\n\n新段");
  });

  it("clear 同时清掉暂挂 final", () => {
    const { editor, state } = makeEditor("旧");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("段一");
    state.editing = true;
    state.markdown = "手写"; // 前缀破坏 + isEditing → 暂挂
    tracker.applyFinal("定稿");
    tracker.clear();
    state.editing = false;
    tracker.flushPendingFinal();
    expect(editor.getMarkdown()).toBe("手写"); // 暂挂已随 clear 丢弃
  });
});

describe("voiceDraft · 回读校验容错（真机 vditor 序列化差异）", () => {
  /** 模拟 vditor：setValue 后 getValue 恒补尾换行（markdown 文档约定）。 */
  function vditorLikeEditor(initial = "") {
    const { editor, state } = makeEditor(initial);
    const rawGet = editor.getMarkdown;
    editor.getMarkdown = () => `${rawGet()}\n`;
    return { editor, state };
  }

  it("14. getValue 补尾换行不触发降级，partial 持续 replace", () => {
    const { editor } = vditorLikeEditor("");
    const tracker = new VoiceDraftTracker(() => editor);
    expect(tracker.applyPartial("第一句")).toBe(true);
    expect(tracker.applyPartial("第一句，第二句")).toBe(true);
    expect(tracker.applyPartial("第一句，第二句，第三句")).toBe(true);
    expect(tracker.hasDraft()).toBe(true);
    // 编辑器实际内容（去 vditor 尾换行）= 最新快照，无重复追加
    expect(editor.getMarkdown().replace(/\n+$/, "")).toBe("第一句，第二句，第三句");
  });

  it("14b. 尾换行容错下 final 权威覆盖正常", () => {
    const { editor } = vditorLikeEditor("");
    const tracker = new VoiceDraftTracker(() => editor);
    tracker.applyPartial("语音中间态");
    expect(tracker.applyFinal("语音定稿，带标点。")).toBe(true);
    expect(editor.getMarkdown().replace(/\n+$/, "")).toBe("语音定稿，带标点。");
    expect(tracker.hasDraft()).toBe(false);
  });
});
