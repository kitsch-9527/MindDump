import { Native } from "../bridge/native";

/**
 * 外观设置的全局落地：主题（data-theme）与玻璃透明度（--md-glass-alpha）。
 * 启动（main.ts bootstrap）与设置页修改共用，避免「重启后需进设置页才生效」。
 */
export function applyAppearance(input: { theme?: string; glassAlpha?: number }): void {
  const root = document.documentElement;
  const theme = input.theme || "auto";
  if (theme === "auto") root.removeAttribute("data-theme");
  else root.setAttribute("data-theme", theme);
  if (typeof input.glassAlpha === "number" && Number.isFinite(input.glassAlpha)) {
    root.style.setProperty("--md-glass-alpha", String(input.glassAlpha));
  }
}

/** 应用冷启动时调用一次：读取 DataStore 设置并应用（失败保底跟随系统）。 */
export async function bootstrapAppearance(): Promise<void> {
  try {
    const s = await Native.getSettings();
    applyAppearance(s);
  } catch (e) {
    console.warn("[MindDump] appearance bootstrap failed", e);
  }
}
