import { writable, derived } from "svelte/store";
import { Native } from "../bridge/native";

/**
 * @property content 用户正文纯文本，不含附件路径。
 *   附件通过 [mediaItems] 独立管理。
 * @property capsuleType Web 端颜色名。桥接层（MindDumpWebBridge）自动映射为核心语义值：
 *   `RED→IMPORTANT` `ORANGE→TODO` `PURPLE→INSPIRATION` `GREEN→CHAT` `BLUE→FLASH`
 * @property mediaItems 附件列表，参考 [CapsuleMediaItem]。
 */
export interface CapsuleItem {
  id: string;
  content: string;
  capsuleType: "RED" | "ORANGE" | "PURPLE" | "GREEN" | "BLUE";
  tags: string[];
  source: string;
  attributionSource: string | null;
  todoItems: TodoItemJson[];
  mediaItems: MediaItemJson[];
  createdAt: number;
  updatedAt: number;
}

/** Web 颜色名 → 显示用语义标签 */
const CAPSULE_TYPE_LABEL: Record<string, string> = {
  RED: "重要",
  ORANGE: "待办",
  BLUE: "闪念",
  GREEN: "聊天",
  PURPLE: "灵感",
};

/** 根据 Web 颜色名获取显示标签 */
export function capsuleDisplayLabel(type: string): string {
  return CAPSULE_TYPE_LABEL[type] || type;
}

export interface TodoItemJson {
  text: string;
  completed: boolean;
  order: number;
}

export interface MediaItemJson {
  uri: string;
  mimeType: string;
  isVoice: boolean;
  fileName: string;
}

interface DateGroup {
  date: string;
  capsules: CapsuleItem[];
}

export const dateGroups = writable<DateGroup[]>([]);
export const loading = writable(false);
export const typeFilter = writable<string>("ALL");
export const searchQuery = writable("");

export const filteredGroups = derived(
  [dateGroups, searchQuery, typeFilter],
  ([$groups, $query, $typeFilter]) => {
    let result = $groups;
    if ($typeFilter !== "ALL") {
      result = result.map(g => ({
        ...g,
        capsules: g.capsules.filter(c => c.capsuleType === $typeFilter),
      })).filter(g => g.capsules.length > 0);
    }
    if ($query.trim()) {
      const q = $query.toLowerCase();
      result = result.map(g => ({
        ...g,
        capsules: g.capsules.filter(c =>
          c.content.toLowerCase().includes(q) ||
          c.tags.some(t => t.toLowerCase().includes(q))
        ),
      })).filter(g => g.capsules.length > 0);
    }
    return result;
  }
);

export async function loadDates() {
  loading.set(true);
  try {
    const dates = await Native.getCapsuleDates();
    dateGroups.set(dates.map((d: string) => ({ date: d, capsules: [] })));
    // 加载每个日期下的胶囊数据（懒加载未实现，直接全量加载）
    await Promise.all(dates.map(d => loadCapsulesForDate(d)));
  } finally {
    loading.set(false);
  }
}

export async function loadCapsulesForDate(date: string) {
  try {
    const capsules = await Native.getCapsulesByDate(date);
    dateGroups.update(groups =>
      groups.map(g => (g.date === date ? { ...g, capsules } : g))
    );
  } catch (e) {
    console.error("Failed to load capsules for date", date, e);
  }
}

// Archived (deleted) capsules
export const archivedDateGroups = writable<DateGroup[]>([]);

export async function loadArchivedDates() {
  try {
    const dates = await Native.getArchivedCapsuleDates();
    archivedDateGroups.set(dates.map((d: string) => ({ date: d, capsules: [] })));
    // Load capsules for each date
    for (const date of dates) {
      await loadArchivedCapsulesForDate(date);
    }
  } catch (e) {
    console.error("Failed to load archived dates", e);
  }
}

export async function loadArchivedCapsulesForDate(date: string) {
  try {
    const capsules = await Native.getArchivedCapsulesByDate(date);
    archivedDateGroups.update(groups =>
      groups.map(g => (g.date === date ? { ...g, capsules } : g))
    );
  } catch (e) {
    console.error("Failed to load archived capsules for date", date, e);
  }
}

export function removeArchivedCapsuleFromGroups(id: string) {
  archivedDateGroups.update(groups =>
    groups
      .map(g => ({
        ...g,
        capsules: g.capsules.filter(c => c.id !== id),
      }))
      .filter(g => g.capsules.length > 0)
  );
}
