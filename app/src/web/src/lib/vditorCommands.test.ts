import { describe, expect, it, vi } from "vitest";
import {
  MAIN_TOOLBAR_ITEMS,
  MEDIA_BAR_ITEMS,
  MORE_PANEL_ITEMS,
  buildCommandToolbar,
  execCommand,
  isCommandActive,
  isCommandDisabled,
} from "./vditorCommands";

/**
 * 自绘工具栏命令驱动（08 号 T1.7 / 设计稿 §4.2 命令映射表）。
 *
 * vditor 3.10.4 无官方命令 API；隐藏命令按钮经 dispatchEvent(CustomEvent("click"))
 * 驱动（MenuItem 不校验 isTrusted），undo/redo 直调公开的 vditor.undo.undo/redo，
 * 激活态镜像读取隐藏按钮上的 vditor-menu--current/--disabled，不重造格式检测。
 */

function fakeVditor(elements: Record<string, any> = {}) {
  const undo = vi.fn();
  const redo = vi.fn();
  return {
    vditor: { toolbar: { elements }, undo: { undo, redo } },
    _undo: undo,
    _redo: redo,
  };
}

function fakeButton(classes: string[] = []) {
  const dispatched: any[] = [];
  const button = {
    classList: { contains: (c: string) => classes.includes(c) },
    dispatchEvent: (e: any) => dispatched.push(e),
    _dispatched: dispatched,
  };
  return { children: [button], _button: button };
}

describe("execCommand · 隐藏按钮驱动", () => {
  it("bold 触发隐藏按钮的 click 事件", () => {
    const v = fakeVditor({ bold: fakeButton() });
    const ok = execCommand(v, "bold");

    expect(ok).toBe(true);
    expect(v.vditor.toolbar.elements.bold._button._dispatched).toHaveLength(1);
    expect(v.vditor.toolbar.elements.bold._button._dispatched[0].type).toBe("click");
    expect(v._undo).not.toHaveBeenCalled();
  });

  it("undo 直调公开 vditor.undo.undo（不经隐藏按钮）", () => {
    const v = fakeVditor();
    execCommand(v, "undo");
    expect(v._undo).toHaveBeenCalledTimes(1);
    expect(v._undo).toHaveBeenCalledWith(v.vditor);
  });

  it("redo 直调公开 vditor.undo.redo", () => {
    const v = fakeVditor();
    execCommand(v, "redo");
    expect(v._redo).toHaveBeenCalledTimes(1);
  });

  it("更多面板项 ordered-list / quote / code 同走隐藏按钮", () => {
    const v = fakeVditor({ "ordered-list": fakeButton(), quote: fakeButton(), code: fakeButton() });
    expect(execCommand(v, "ordered-list")).toBe(true);
    expect(execCommand(v, "quote")).toBe(true);
    expect(execCommand(v, "code")).toBe(true);
    expect(v.vditor.toolbar.elements.quote._button._dispatched[0].type).toBe("click");
  });

  it("按钮缺失时返回 false 不抛错（vditor 未就绪防御）", () => {
    const v = fakeVditor({});
    expect(execCommand(v, "bold")).toBe(false);
    expect(execCommand(null, "bold")).toBe(false);
  });
});

describe("激活/禁用态镜像（只读隐藏按钮 class）", () => {
  it("vditor-menu--current → 激活", () => {
    const v = fakeVditor({ bold: fakeButton(["vditor-menu--current"]) });
    expect(isCommandActive(v, "bold")).toBe(true);
    expect(isCommandActive(v, "italic")).toBe(false);
  });

  it("vditor-menu--disabled → 禁用（如无内容时 undo）", () => {
    const v = fakeVditor({ undo: fakeButton(["vditor-menu--disabled"]) });
    expect(isCommandDisabled(v, "undo")).toBe(true);
  });

  it("目标缺失 → 未激活未禁用", () => {
    expect(isCommandActive(null, "bold")).toBe(false);
    expect(isCommandDisabled(null, "bold")).toBe(false);
  });
});

describe("工具栏定稿集", () => {
  it("主行 7 项：撤销 重做 粗体 斜体 删除线 无序列表 勾选列表", () => {
    expect(MAIN_TOOLBAR_ITEMS.map((i) => i.name)).toEqual([
      "undo", "redo", "bold", "italic", "strike", "list", "check",
    ]);
  });

  it("主行媒体组：相册 拍照 默认进命令栏（用户要求：编辑功能区域默认可见）", () => {
    expect(MEDIA_BAR_ITEMS.map((i) => i.name)).toEqual(["gallery", "camera"]);
    expect(MEDIA_BAR_ITEMS.map((i) => i.kind)).toEqual(["gallery", "camera"]);
  });

  it("更多面板：有序列表 引用 代码（+语音仅编辑页）；相册/拍照移到主行后不再重复", () => {
    expect(MORE_PANEL_ITEMS.map((i) => i.name)).toEqual([
      "ordered-list", "quote", "code", "voice",
    ]);
    expect(MORE_PANEL_ITEMS.find((i) => i.name === "voice")?.editorOnly).toBe(true);
    expect(MORE_PANEL_ITEMS.some((i) => i.name === "gallery" || i.name === "camera")).toBe(false);
  });

  it("命令栏图标为细线条（stroke 轮廓风格，非 fill 实心）", () => {
    for (const item of [...MAIN_TOOLBAR_ITEMS, ...MEDIA_BAR_ITEMS, ...MORE_PANEL_ITEMS]) {
      expect(item.icon, item.name).toContain("fill=\"none\"");
      expect(item.icon, item.name).toContain("stroke=\"currentColor\"");
      expect(item.icon, item.name).not.toMatch(/stroke-width="([3-9]|2[^".0-9])/); // ≤2px 线宽
    }
  });

  it("主行 10 项布局预算：9 命令钮 28px + ⋯ 定宽 22px，窄卡 324px 内宽下 ⋯ 完整显示不被裁", () => {
    // 组件层布局约定（SiyuanEditor .command-bar）：命令钮 flex 1 1 36px / min 28；
    // ⋯更多 定宽 22（三点图标小，且是溢出时唯一被顶裁的钮——用户反馈修复）。
    const cmdBtns = MAIN_TOOLBAR_ITEMS.length + MEDIA_BAR_ITEMS.length; // 9
    expect(cmdBtns).toBe(9);
    // 窄卡（360dp 屏）：编辑卡 336 − command-bar padding 12 = 内宽 324；gap 4×9
    const tight = cmdBtns * 28 + 22 + 9 * 4 + 12;
    expect(tight).toBeLessThanOrEqual(324);
    // 宽屏舒展：640 限宽内放得下
    const roomy = cmdBtns * 36 + 22 + 9 * 8 + 16;
    expect(roomy).toBeLessThanOrEqual(640);
  });

  it("vditor options.toolbar 保留 13 命令项保证 elements 键齐全，且不再注册媒体/语音自定义项", () => {
    const toolbar = buildCommandToolbar();
    const names = toolbar.filter((i: any) => typeof i === "object").map((i: any) => i.name);
    expect(names).toEqual([
      "undo", "redo", "bold", "italic", "strike", "list", "ordered-list", "check", "quote", "code",
    ]);
    expect(toolbar.some((i: any) => i.name === "gallery-insert")).toBe(false);
    expect(toolbar.some((i: any) => i.name === "camera-insert")).toBe(false);
    expect(toolbar.some((i: any) => i.name === "voice-append")).toBe(false);
  });
});
