import { writable, derived } from "svelte/store";
import { Native } from "../bridge/native";

export interface CapsuleItem {
  id: string;
  content: string;
  capsuleType: "RED" | "ORANGE" | "YELLOW" | "GREEN" | "BLUE";
  tags: string[];
  source: string;
  attributionSource: string | null;
  todoItems: TodoItemJson[];
  mediaItems: MediaItemJson[];
  createdAt: number;
  updatedAt: number;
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
