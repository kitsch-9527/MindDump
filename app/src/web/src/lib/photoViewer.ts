import PhotoSwipe from "photoswipe";
import PhotoSwipeLightbox from "photoswipe/lightbox";
import "photoswipe/style.css";
import { Native } from "../bridge/native";

/**
 * 图片查看器（PhotoSwipe 5 成熟组件）：
 * - 单指左右滑动切换、双击/双指缩放、下滑关闭、点击背景关闭；
 * - 采集图片真实尺寸后打开（PhotoSwipe 需要 width/height 做布局与缩放）。
 */

export interface PhotoSource {
  src: string;
  width?: number | null;
  height?: number | null;
  alt?: string;
}

function loadNaturalSize(src: string, timeoutMs = 2500): Promise<{ w: number; h: number }> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    const timer = setTimeout(() => reject(new Error("timeout")), timeoutMs);
    img.onload = () => {
      clearTimeout(timer);
      resolve({ w: img.naturalWidth || 1600, h: img.naturalHeight || 1200 });
    };
    img.onerror = () => {
      clearTimeout(timer);
      reject(new Error("load_failed"));
    };
    img.src = src;
  });
}

async function toPswpItems(sources: PhotoSource[]): Promise<Array<{ src: string; width: number; height: number; alt: string }>> {
  return Promise.all(
    sources.map(async (s) => {
      if (s.width && s.height && s.width > 0 && s.height > 0) {
        return { src: s.src, width: s.width, height: s.height, alt: s.alt || "" };
      }
      const size = await loadNaturalSize(s.src).catch(() => ({ w: 1600, h: 1200 }));
      return { src: s.src, width: size.w, height: size.h, alt: s.alt || "" };
    }),
  );
}

/** 打开图片查看器；startIndex 为初始图片下标。 */
export async function openPhotoViewer(sources: PhotoSource[], startIndex = 0): Promise<void> {
  if (!sources.length) return;
  const items = await toPswpItems(sources);
  const lightbox = new PhotoSwipeLightbox({
    dataSource: items,
    pswpModule: PhotoSwipe,
    bgOpacity: 0.96,
    showHideAnimationType: "fade",
    padding: { top: 8, bottom: 8, left: 8, right: 8 },
  });
  lightbox.on("close", () => {
    try {
      lightbox.destroy();
    } finally {
      // 兜底：destroy 异常时也移除节点，避免残留全屏层挡住后续点击
      document.querySelectorAll(".pswp").forEach((el) => el.remove());
    }
  });
  lightbox.init();
  lightbox.loadAndOpen(Math.max(0, Math.min(startIndex, items.length - 1)));
}

/** 拉取胶囊全部附件并打开（固定从第 index 张开始）。 */
export async function openCapsulePhotoViewer(capsuleId: string, index = 0, fallbackUri?: string | null): Promise<void> {
  let sources: PhotoSource[] = [];
  try {
    const { items } = await Native.getMediaItems(capsuleId);
    sources = (items || [])
      .filter((m) => !!m.uri)
      .map((m) => ({ src: m.uri, width: m.width, height: m.height }));
  } catch (e) {
    console.warn("[MindDump] load media for viewer failed", e);
  }
  if (!sources.length && fallbackUri) sources = [{ src: fallbackUri }];
  if (!sources.length) return;
  await openPhotoViewer(sources, index);
}
