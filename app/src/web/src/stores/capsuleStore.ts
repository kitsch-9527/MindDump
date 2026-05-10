import { writable, derived } from "svelte/store";
import { Native } from "../bridge/native";

export interface CapsuleItem {
  id: string;
  content: string;
  capsuleType: "IMPORTANT" | "TODO" | "FLASH" | "CHAT" | "INSPIRATION";
  tags: string[];
  source: string;
  attributionSource: string | null;
  todoItems: TodoItemJson[];
  mediaItems: MediaItemJson[];
  createdAt: number;
  updatedAt: number;
}

export interface TodoItemJson {
  id: number;
  text: string;
  completed: boolean;
  order: number;
  doneAt: number | null;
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
// Valid values: "ALL" | "IMPORTANT" | "TODO" | "FLASH" | "CHAT" | "INSPIRATION"
export const typeFilter = writable<"ALL" | "IMPORTANT" | "TODO" | "FLASH" | "CHAT" | "INSPIRATION">("ALL");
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
          c.tags.some(t => t.toLowerCase().includes(q)) ||
          (c.attributionSource && c.attributionSource.toLowerCase().includes(q))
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
    const populated = await Promise.all(
      dates.map(async (date: string) => {
        const capsules = await Native.getCapsulesByDate(date);
        return { date, capsules } as DateGroup;
      })
    );
    dateGroups.set(populated);
  } catch (e) {
    console.error("loadDates: ERROR:", e);
  } finally {
    loading.set(false);
  }
}

export const archivedDateGroups = writable<DateGroup[]>([]);

export async function loadArchivedDates() {
    try {
        const dates = await Native.getArchivedCapsuleDates();
        const populated = await Promise.all(
            dates.map(async (date: string) => {
                const capsules = await Native.getArchivedCapsulesByDate(date);
                return { date, capsules } as DateGroup;
            })
        );
        archivedDateGroups.set(populated);
    } catch (e) {
        console.error("loadArchivedDates: ERROR:", e);
    }
}

export function removeCapsuleFromGroups(id: string) {
    dateGroups.update(groups =>
        groups
            .map(g => ({
                ...g,
                capsules: g.capsules.filter(c => c.id !== id),
            }))
            .filter(g => g.capsules.length > 0)
    );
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
