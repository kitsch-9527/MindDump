/**
 * 任务行解析与命令集（25 号 §6.2）。
 *
 * 正文里的任务行是待办的唯一真相（X1）。本模块是 core `TaskLines.kt` 的 TypeScript 同源实现：
 * 两端共用同一份黄金用例（`core/src/test/resources/todo/task-lines.golden.json`，由 taskLines.test.ts 读取），
 * 改规则必须双端同一提交（G2）。
 *
 * 「第 k 条」= 正文按行序第 k 条**有文本**的任务行（从 0 起，嵌套的子任务也占序号）。
 * 改写只动目标行的标记或文本，缩进、列表符、间距原样保留。
 */

/** 与 Kotlin 侧 TASK_LINE 逐字一致：列表符 `-`/`*`/`+`，标记 ` `/`x`/`X`。 */
const TASK_LINE = /^(\s*[-*+]\s+)\[( |x|X)\](\s*)(.*)$/;

export interface TaskLine {
  /** 在正文里的行号（0 起）。 */
  line: number;
  /** 任务文本（已 trim）。 */
  text: string;
  done: boolean;
}

interface Matched extends TaskLine {
  /** 列表符及其后的空白（含缩进），追加任务行时沿用。 */
  prefix: string;
}

/** 全部匹配任务行语法的行（含空文本），按行序。 */
function matchAll(markdown: string): Matched[] {
  const out: Matched[] = [];
  (markdown ?? "").split("\n").forEach((raw, line) => {
    const m = TASK_LINE.exec(raw);
    if (!m) return;
    out.push({ line, text: m[4].trim(), done: m[2] !== " ", prefix: m[1] });
  });
  return out;
}

/** 有文本的任务行，按行序；下标即序号。刚敲出来还没有文本的 `- [ ]` 不算待办。 */
export function parseTaskLines(markdown: string): TaskLine[] {
  return matchAll(markdown)
    .filter((m) => m.text !== "")
    .map(({ line, text, done }) => ({ line, text, done }));
}

/** 改第 k 条任务行的完成态；已是目标态时原样返回（幂等）。 */
export function setTaskDone(markdown: string, ordinal: number, done: boolean): string {
  const target = taskAt(markdown, ordinal);
  if (target.done === done) return markdown;
  return editLine(markdown, target.line, (m) => {
    const marker = !done ? " " : m[2] === "X" ? "X" : "x";
    return `${m[1]}[${marker}]${m[3]}${m[4]}`;
  });
}

/** 改第 k 条任务行的文本；标记与行格式不变。 */
export function setTaskText(markdown: string, ordinal: number, text: string): string {
  const clean = singleLine(text);
  const target = taskAt(markdown, ordinal);
  if (target.text === clean) return markdown;
  return editLine(markdown, target.line, (m) => {
    const marker = target.done ? m[2] : " ";
    return `${m[1]}[${marker}]${m[3] || " "}${clean}`;
  });
}

/**
 * 在最后一条任务行的下一行追加一条；沿用最后一条顶层任务行的列表符与间距，
 * 正文没有任务行时用 `- ` 并空一行接在末尾。
 */
export function addTaskLine(markdown: string, text: string, done = false): string {
  const clean = singleLine(text);
  const matches = matchAll(markdown);
  const topLevels = matches.filter((m) => !/^\s/.test(m.prefix));
  const line = `${topLevels.length ? topLevels[topLevels.length - 1].prefix : "- "}[${done ? "x" : " "}] ${clean}`;
  if (matches.length === 0) {
    const base = (markdown ?? "").replace(/\n+$/, "");
    return base.trim() === "" ? line : `${base}\n\n${line}`;
  }
  const lines = markdown.split("\n");
  lines.splice(matches[matches.length - 1].line + 1, 0, line);
  return lines.join("\n");
}

/** 删除第 k 条任务行这一行；它的缩进子行不随删（与手动删一行一致）。 */
export function removeTaskLine(markdown: string, ordinal: number): string {
  const target = taskAt(markdown, ordinal);
  const lines = markdown.split("\n");
  lines.splice(target.line, 1);
  return lines.join("\n");
}

/**
 * 在任务行序内移动：取出第 from 条，插到「目标位之前一条任务行」之后；
 * to == 0 时插在首条任务行之前。其他行的相对位置不动。
 */
export function moveTaskLine(markdown: string, from: number, to: number): string {
  const tasks = parseTaskLines(markdown);
  if (!Number.isInteger(from) || from < 0 || from >= tasks.length) throw new Error(`todo_index:${from}`);
  if (!Number.isInteger(to) || to < 0 || to >= tasks.length) throw new Error(`todo_index:${to}`);
  if (from === to) return markdown;
  const lines = markdown.split("\n");
  const [moving] = lines.splice(tasks[from].line, 1);
  const rest = parseTaskLines(lines.join("\n"));
  const insertAt = to === 0 ? rest[0].line : rest[to - 1].line + 1;
  lines.splice(insertAt, 0, moving);
  return lines.join("\n");
}

/**
 * 标记三方合并（25 号 X7 / C2 / C4）。
 *
 * base = 上次与原生同步的正文，mine = 本地正文，theirs = 外部最新正文。
 * 外部相对基线**只改了任务标记**时，把这些标记变化套到本地正文并返回合并结果；
 * 其余任何差异（外部增删行、改文本、动非任务行）都返回 null，交给调用方按冲突处理。
 * 本地也改了同一条的标记时本地优先；本地把这一条改没了对不上时不动它。
 */
export function mergeTaskMarkers(base: string, mine: string, theirs: string): string | null {
  // 行尾换行不算差异：vditor 的正文恒带一个结尾 \n，而落库正文被 trim 过
  const baseLines = base.replace(/\n+$/, "").split("\n");
  const theirLines = theirs.replace(/\n+$/, "").split("\n");
  if (baseLines.length !== theirLines.length) return null;
  const external: Array<{ line: number; done: boolean }> = [];
  for (let i = 0; i < baseLines.length; i++) {
    if (baseLines[i] === theirLines[i]) continue;
    const b = TASK_LINE.exec(baseLines[i]);
    const t = TASK_LINE.exec(theirLines[i]);
    // 只有「同一行、仅标记不同」才算外部勾选
    if (!b || !t || b[1] !== t[1] || b[3] !== t[3] || b[4] !== t[4]) return null;
    external.push({ line: i, done: t[2] !== " " });
  }
  if (external.length === 0) return null;

  // 行号 → 序号：本地这一条还在同一行、文本与标记都没被本地改过，才套用外部标记（否则本地优先 / 跳过）
  const baseTasks = parseTaskLines(base);
  const ordinalOfLine = new Map<number, number>();
  baseTasks.forEach((t, ordinal) => ordinalOfLine.set(t.line, ordinal));

  let out = mine;
  for (const { line, done } of external) {
    const ordinal = ordinalOfLine.get(line);
    if (ordinal === undefined) continue;
    const baseTask = baseTasks[ordinal];
    const local = parseTaskLines(out)[ordinal];
    if (!local || local.line !== line || local.text !== baseTask.text || local.done !== baseTask.done) continue;
    out = setTaskDone(out, ordinal, done);
  }
  return out;
}

function taskAt(markdown: string, ordinal: number): TaskLine {
  const line = parseTaskLines(markdown)[ordinal];
  if (!line) throw new Error(`todo_index:${ordinal}`);
  return line;
}

function editLine(markdown: string, line: number, edit: (m: RegExpExecArray) => string): string {
  const lines = markdown.split("\n");
  const m = TASK_LINE.exec(lines[line]);
  if (!m) return markdown;
  lines[line] = edit(m);
  return lines.join("\n");
}

/** 任务文本必须单行且非空：换行折成空格。 */
function singleLine(text: string): string {
  const clean = text.replace(/[\r\n]+/g, " ").trim();
  if (clean === "") throw new Error("empty_todo_text");
  return clean;
}
