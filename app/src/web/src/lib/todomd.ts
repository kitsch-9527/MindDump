/**
 * D-12：`- [ ] ` 任务行直录双轨。
 * ORANGE 胶囊：extractTodoLines → todo_items 落库（与正文双轨收敛，05 §6.5）；
 * 其余类型：保留 Markdown 语法原样（不解析）。
 */

const TASK_RE = /^(\s*[-*+]\s+)\[( |x|X)\](\s*)(.*)$/;

export interface TodoLine {
  /** 0-based 行号。 */
  line: number;
  text: string;
  done: boolean;
}

export function isTodoLine(line: string): boolean {
  return TASK_RE.test(line);
}

export function extractTodoLines(markdown: string): TodoLine[] {
  const out: TodoLine[] = [];
  (markdown || "").split("\n").forEach((line, i) => {
    const m = TASK_RE.exec(line);
    if (m) out.push({ line: i, text: m[4].trim(), done: m[2].toLowerCase() === "x" });
  });
  return out;
}

export function toggleTodoLine(line: string): string {
  const m = TASK_RE.exec(line);
  if (!m) return line;
  const nextMark = m[2].toLowerCase() === "x" ? " " : "x";
  return `${m[1]}[${nextMark}]${m[3]}${m[4]}`;
}

/** 双轨收敛（05 §6.5）：把任务行的文本/完成态改写为给定值（保留缩进与列表符）。 */
export function rewriteTodoLine(line: string, text: string, done: boolean): string {
  const m = TASK_RE.exec(line);
  if (!m) return line;
  return `${m[1]}[${done ? "x" : " "}]${m[3] || " "}${text}`;
}

export interface TodoCount {
  total: number;
  done: number;
}

export function countTodoLines(markdown: string): TodoCount {
  const todos = extractTodoLines(markdown);
  return { total: todos.length, done: todos.filter((t) => t.done).length };
}
