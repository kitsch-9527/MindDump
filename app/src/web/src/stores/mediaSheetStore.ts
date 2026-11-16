import { writable } from "svelte/store";

/** 全局图片列表弹层状态（渲染在 body 级，避免卡片 transform 造成的层级/裁剪问题）。 */
export interface MediaSheetState {
  open: boolean;
  capsuleId: string;
  count: number;
}

export const mediaSheet = writable<MediaSheetState>({ open: false, capsuleId: "", count: 0 });

export function openMediaSheet(capsuleId: string, count: number): void {
  // 清理可能残留的查看器节点（异常关闭时），避免全屏层挡住图片列表的点击
  document.querySelectorAll(".pswp").forEach((el) => el.remove());
  mediaSheet.set({ open: true, capsuleId, count });
}

export function closeMediaSheet(): void {
  mediaSheet.update((s) => ({ ...s, open: false }));
}
