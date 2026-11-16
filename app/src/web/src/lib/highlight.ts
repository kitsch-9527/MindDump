/**
 * D-10：搜索命中关键词高亮 —— 先 HTML 转义再做 <mark> 包裹（防注入/防截断错位）。
 * 大小写不敏感、保留原文大小写、空 query 原样返回（仅转义）。
 */

export function escapeHtml(s: string): string {
  return s
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function highlightText(text: string, query: string): string {
  const escaped = escapeHtml(text);
  const q = (query || "").trim();
  if (!q) return escaped;
  const escapedQ = escapeHtml(q).replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  // 转义后再匹配（escapeHtml 不会改变字母大小写，匹配语义一致）
  return escaped.replace(new RegExp(escapedQ, "gi"), (m) => `<mark>${m}</mark>`);
}
