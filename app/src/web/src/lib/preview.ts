/**
 * α4（CC-2 修正）：列表预览文本净化 —— 去 Markdown 符号但【保留数字与正文语义】。
 * 旧实现 `content.replace(/[*#\-\d.]/g, "")` 把「3点开会」吃成「点开会」（信息失真）。
 * 规则（04 §2：去 MD 符号后截 120 字符）：
 *  - 标题井号、强调星号下划线、行内代码反引号、引用角标 → 去标记留文本
 *  - 图片/链接 → 留 label
 *  - 列表标记 `- `/`1. `、任务标记 `[ ]`/`[x]` → 去标记留文本
 *  - 折叠空白，超长截断加 …
 */

const LIST_MARKER = /^\s*(?:[-*+]|\d+[.)])\s+/;
const TASK_MARKER = /^\s*[-*+]\s+\[( |x|X)\]\s*/;
const INLINE_MARKS = /(\*\*|__|\*|_|`)/g;

export function previewFromContent(content: string, max = 120): string {
  const lines = (content || "")
    .split("\n")
    .map((rawLine) => {
      let line = rawLine;
      // 图片/链接 → 留 label（先处理，避免 [ ] 被当任务标记吃掉）
      line = line.replace(/!\[([^\]]*)\]\([^)]*\)/g, "$1");
      line = line.replace(/\[([^\]]*)\]\([^)]*\)/g, "$1");
      // 任务标记 → 去标记留文本
      line = line.replace(TASK_MARKER, "");
      // 列表标记
      line = line.replace(LIST_MARKER, "");
      // 引用/标题标记（行首连续 # 或 >）
      line = line.replace(/^\s{0,3}(#{1,6}|>)\s+/, "");
      // 行内强调/代码标记
      line = line.replace(INLINE_MARKS, "");
      return line.trim();
    })
    .filter((l) => l.length > 0);

  const joined = lines.join(" ").replace(/\s+/g, " ").trim();
  if (joined.length <= max) return joined;
  return joined.slice(0, max) + "…";
}
