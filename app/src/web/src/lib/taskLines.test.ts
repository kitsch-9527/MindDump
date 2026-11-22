import { describe, expect, it } from "vitest";
// 与 core 的 TaskLinesTest 共用同一份用例（25 号 G2）：两端规则同源
import golden from "../../../../../core/src/test/resources/todo/task-lines.golden.json";
import {
  addTaskLine,
  mergeTaskMarkers,
  moveTaskLine,
  parseTaskLines,
  removeTaskLine,
  setTaskDone,
  setTaskText,
} from "./taskLines";

interface GoldenParse {
  name: string;
  markdown: string;
  expect: Array<{ line: number; text: string; done: boolean }>;
}
interface GoldenCommand {
  name: string;
  cmd: string;
  args: unknown[];
  markdown: string;
  expect?: string;
  error?: string;
}
const parseCases = golden.parse as GoldenParse[];
const commandCases = golden.commands as GoldenCommand[];

function run(cmd: string, markdown: string, args: unknown[]): string {
  switch (cmd) {
    case "setDone":
      return setTaskDone(markdown, args[0] as number, args[1] as boolean);
    case "setText":
      return setTaskText(markdown, args[0] as number, args[1] as string);
    case "add":
      return addTaskLine(markdown, args[0] as string, args[1] as boolean);
    case "remove":
      return removeTaskLine(markdown, args[0] as number);
    case "move":
      return moveTaskLine(markdown, args[0] as number, args[1] as number);
    default:
      throw new Error(`unknown cmd in golden: ${cmd}`);
  }
}

describe("taskLines · 黄金用例（与 core TaskLinesTest 共用同一份）", () => {
  it("用例集本身够全：解析 ≥ 15、命令 ≥ 36", () => {
    expect(parseCases.length).toBeGreaterThanOrEqual(15);
    expect(commandCases.length).toBeGreaterThanOrEqual(36);
  });

  it("parse：每条用例的结果与用例集一致", () => {
    for (const c of parseCases) {
      expect(parseTaskLines(c.markdown), `parse · ${c.name}`).toEqual(c.expect);
    }
  });

  it("命令：每条用例的输出或错误码与用例集一致", () => {
    for (const c of commandCases) {
      const label = `${c.cmd} · ${c.name}`;
      if (c.error) {
        expect(() => run(c.cmd, c.markdown, c.args), label).toThrowError(c.error);
      } else {
        expect(run(c.cmd, c.markdown, c.args), label).toBe(c.expect);
      }
    }
  });
});

describe("mergeTaskMarkers · 外部标记变化的三方合并（25 号 X7）", () => {
  const base = "周末\n- [ ] 买牛奶\n- [x] 回邮件";

  it("外部只勾了标记 → 套到本地，本地改动原样保留", () => {
    const mine = "周末！\n- [ ] 买牛奶\n- [x] 回邮件\n\n我新写的一行";
    const theirs = "周末\n- [x] 买牛奶\n- [x] 回邮件";
    expect(mergeTaskMarkers(base, mine, theirs)).toBe("周末！\n- [x] 买牛奶\n- [x] 回邮件\n\n我新写的一行");
  });

  it("外部取消勾选同样套用", () => {
    const theirs = "周末\n- [ ] 买牛奶\n- [ ] 回邮件";
    expect(mergeTaskMarkers(base, "我改了标题\n- [ ] 买牛奶\n- [x] 回邮件", theirs)).toBe(
      "我改了标题\n- [ ] 买牛奶\n- [ ] 回邮件",
    );
  });

  it("外部增删行 → null（交给冲突处理）", () => {
    expect(mergeTaskMarkers(base, base, `${base}\n- [ ] 新行`)).toBeNull();
    expect(mergeTaskMarkers(base, base, "周末\n- [ ] 买牛奶")).toBeNull();
  });

  it("外部改了文本或非任务行 → null", () => {
    expect(mergeTaskMarkers(base, base, "周末\n- [x] 买两盒牛奶\n- [x] 回邮件")).toBeNull();
    expect(mergeTaskMarkers(base, base, "周六\n- [x] 买牛奶\n- [x] 回邮件")).toBeNull();
  });

  it("行尾换行不算差异：本地带结尾 \n、外部落库被 trim 过也照样合并", () => {
    const mine = `${base}\n`; // vditor 的 getValue() 形态
    const theirs = "周末\n- [x] 买牛奶\n- [x] 回邮件"; // 服务端 trim 过的落库形态
    expect(mergeTaskMarkers(base, mine, theirs)).toBe("周末\n- [x] 买牛奶\n- [x] 回邮件\n");
  });

  it("外部没有任何变化 → null", () => {
    expect(mergeTaskMarkers(base, "本地改了\n- [ ] 买牛奶\n- [x] 回邮件", base)).toBeNull();
  });

  it("本地把这一条的文本改了 → 不动它，其余照常合并", () => {
    const mine = "周末\n- [ ] 买两盒牛奶\n- [ ] 回邮件";
    const theirs = "周末\n- [x] 买牛奶\n- [ ] 回邮件";
    // 第二条外部取消勾选：本地没动它 → 套用；第一条本地改过文本 → 保持未勾
    expect(mergeTaskMarkers(base, mine, theirs)).toBe("周末\n- [ ] 买两盒牛奶\n- [ ] 回邮件");
  });

  it("本地在这一行之前增删过行（行号对不上）→ 不动它", () => {
    const mine = "周末\n\n多了一行\n- [ ] 买牛奶\n- [x] 回邮件";
    const theirs = "周末\n- [x] 买牛奶\n- [x] 回邮件";
    expect(mergeTaskMarkers(base, mine, theirs)).toBe(mine);
  });
});
