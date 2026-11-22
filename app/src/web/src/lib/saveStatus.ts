/**
 * 编辑页保存状态行（08 号 T2.2 / 设计稿 §4.5）。
 *
 * 数据源：editorStore 的 saving / saveError（既有字段）+ lastSavedAt（persistNow
 * 成功时写的本地字段，不进桥、不持久化）。判定优先级：保存中 > 失败 > 已保存。
 * 组件层保持常驻 18px 行高，状态切换只换文案与颜色，不顶跳布局。
 */

export type SaveStatusState = "saving" | "error" | "saved" | "idle";

export interface SaveStatus {
  state: SaveStatusState;
  text: string;
}

export function saveStatus(saving: boolean, saveError: string | null, lastSavedAt: number | null): SaveStatus {
  if (saving) return { state: "saving", text: "保存中…" };
  if (saveError) return { state: "error", text: "保存失败，点重试" };
  if (lastSavedAt) {
    const t = new Date(lastSavedAt);
    const hh = String(t.getHours()).padStart(2, "0");
    const mm = String(t.getMinutes()).padStart(2, "0");
    return { state: "saved", text: `已保存 ${hh}:${mm}` };
  }
  return { state: "idle", text: "" };
}
