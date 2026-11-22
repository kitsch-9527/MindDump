import { get, writable } from "svelte/store";
import {
  Native,
  type AppSettingsJson,
  type PermissionId,
} from "../bridge/native";
import { applyAppearance } from "../lib/appearance";
import { openPermissionSettings, permissionSnapshot } from "./permissionStore";

/**
 * 设置单源 store（09 号《设置分类导航改造计划》§5）：
 * Settings 壳化后各分类子页共享同一 settings 快照与 patch 通道，
 * 替代旧单页 onMount 直拉；桥契约不变（getSettings/updateSettings 全量单源）。
 */

export const settings = writable<AppSettingsJson | null>(null);
export const settingsLoadError = writable<string | null>(null);
/** patch 写回中的 key（开关禁用态）；null 表示空闲。 */
export const savingKey = writable<string | null>(null);
/** Debug 构建才显示「调试」导航（getAppInfo.debuggable）。 */
export const debuggable = writable(false);
/** 语音模型安装状态（只读检测，voice 分类页与首页摘要共用）。 */
export const voiceModelInstalled = writable(false);

/** 无障碍功能引导弹窗（08 号 §4）：isVolumeTriggerEnabled / showSmartSidebarHandle
 *  两开关拆页后触发点上收到 store；壳层渲染 PermissionPrompt 消费。 */
export interface FeaturePrompt {
  id: PermissionId;
  title: string;
  message: string;
}
export const featurePrompt = writable<FeaturePrompt | null>(null);

export async function openFeaturePrompt(): Promise<void> {
  const prompt = get(featurePrompt);
  featurePrompt.set(null);
  if (prompt) await openPermissionSettings(prompt.id).catch(() => {});
}

export function dismissFeaturePrompt(): void {
  featurePrompt.set(null);
}

/** 首次进入拉取（保活容器下 Settings 挂载一次）。 */
export async function loadSettings(): Promise<void> {
  settingsLoadError.set(null);
  try {
    const s = await Native.getSettings();
    settings.set(s);
    // 主题/玻璃透明度与冷启动 bootstrap 同一实现（appearance.ts）
    applyAppearance(s);
  } catch (e: any) {
    settingsLoadError.set(String(e?.message || e));
  }
}

/** Debug 构建探测（失败按非 Debug 处理）。 */
export async function loadAppInfo(): Promise<void> {
  try {
    const info = await Native.getAppInfo();
    debuggable.set(!!info?.debuggable);
  } catch {
    debuggable.set(false);
  }
}

export async function refreshVoiceModel(): Promise<void> {
  try {
    voiceModelInstalled.set(await Native.isVoiceModelInstalled());
  } catch {
    voiceModelInstalled.set(false);
  }
}

/** 无障碍引导判定（原 Settings.maybePromptAccessibility 平移）。 */
async function maybePromptAccessibility(
  key: keyof AppSettingsJson,
  value: unknown,
): Promise<void> {
  if (
    value !== true ||
    (key !== "isVolumeTriggerEnabled" && key !== "showSmartSidebarHandle")
  ) {
    return;
  }
  let item = get(permissionSnapshot)?.items.find((e) => e.id === "accessibility");
  if (!item) {
    try {
      item = (await Native.getPermissionStatus(["accessibility"])).items[0];
    } catch {
      return;
    }
  }
  if (!item || item.granted) return;
  featurePrompt.set({
    id: "accessibility",
    title:
      key === "isVolumeTriggerEnabled"
        ? "音量键触发需要无障碍服务"
        : "边缘把手需要无障碍服务",
    message:
      "仅监听音量键物理按键事件，不读取屏幕内容。未开启时该功能不会生效。",
  });
}

/** 单字段写回：桥返回全量新快照后热更新 store；外观字段统一走 applyAppearance。 */
export async function patchSetting(
  key: keyof AppSettingsJson,
  value: unknown,
): Promise<void> {
  savingKey.set(String(key));
  try {
    const s = await Native.updateSettings({ [key]: value } as any);
    settings.set(s);
    if (key === "glassAlpha" || key === "theme") applyAppearance(s);
    void maybePromptAccessibility(key, value);
  } catch (e: any) {
    console.error("updateSettings failed", e);
  } finally {
    savingKey.set(null);
  }
}

/** 多字段写回（侧边栏布局重置等）。 */
export async function patchSettings(
  patch: Partial<AppSettingsJson>,
): Promise<void> {
  try {
    const s = await Native.updateSettings(patch as any);
    settings.set(s);
  } catch (e: any) {
    console.error("updateSettings failed", e);
  }
}

/** 智能侧边栏布局重置（21 号 §3.4）：侧边 + 垂直位置回默认；宽高自适应，不再持久化。 */
export async function resetSidebarLayout(): Promise<void> {
  await patchSettings({
    smartSidebarSide: "right",
    smartSidebarHandleYPct: 0.5,
    handleDisplayMode: "always",
    handleSizeScale: 1.0,
    handleOpacity: 0.55,
  } as any);
}
