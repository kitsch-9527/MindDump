import { writable, get } from "svelte/store";
import { Native } from "../bridge/native";
import type { CapsuleItem, TodoItemJson, MediaItemJson } from "./capsuleStore";

export const capsule = writable<CapsuleItem | null>(null);
export const markdown = writable("");
export const todoItems = writable<TodoItemJson[]>([]);
export const mediaItems = writable<MediaItemJson[]>([]);
export const capsuleType = writable<string>("BLUE");
export const loading = writable(false);

let saveTimer: ReturnType<typeof setTimeout> | null = null;

export async function loadCapsule(id: string) {
  loading.set(true);
  try {
    const c = await Native.getCapsule(id) as CapsuleItem;
    capsule.set(c);
    markdown.set(c.content || "");
    todoItems.set(c.todoItems || []);
    mediaItems.set(c.mediaItems || []);
    capsuleType.set(c.capsuleType);
  } finally {
    loading.set(false);
  }
}

const serialized = writable("");

export function scheduleSave() {
  if (saveTimer) clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    const c = getCapsuleSnapshot();
    if (!c) return;
    const prev = get(serialized);
    const next = JSON.stringify(c);
    if (prev === next) return;
    serialized.set(next);
    await Native.saveCapsule(c);
  }, 2000);
}

function getCapsuleSnapshot() {
  const c = get(capsule);
  if (!c) return null;
  return {
    ...c,
    content: get(markdown),
    capsuleType: get(capsuleType),
    todoItems: get(todoItems),
    mediaItems: get(mediaItems),
    updatedAt: Date.now(),
  };
}

markdown.subscribe(() => scheduleSave());
capsuleType.subscribe(() => scheduleSave());
todoItems.subscribe(() => scheduleSave());
mediaItems.subscribe(() => scheduleSave());
