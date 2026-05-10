import { writable, get } from "svelte/store";
import { Native } from "../bridge/native";
import type { CapsuleItem, MediaItemJson } from "./capsuleStore";

export const capsule = writable<CapsuleItem | null>(null);
export const markdown = writable("");
export const mediaItems = writable<MediaItemJson[]>([]);
export const capsuleType = writable<string>("FLASH");
export const loading = writable(false);

let saveTimer: ReturnType<typeof setTimeout> | null = null;

export async function loadCapsule(id: string) {
  loading.set(true);
  try {
    const c = await Native.getCapsule(id) as CapsuleItem | null;
    if (c) {
      capsule.set(c);
      markdown.set(c.content || "");
      mediaItems.set(c.mediaItems || []);
      capsuleType.set(c.capsuleType);
    } else {
      capsule.set(null);
      markdown.set("");
      mediaItems.set([]);
      capsuleType.set("FLASH");
    }
  } catch (e) {
    console.error("loadCapsule: ERROR:", e);
    capsule.set(null);
    markdown.set("");
    mediaItems.set([]);
    capsuleType.set("FLASH");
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
    try {
      await Native.saveCapsule(c);
      serialized.set(next);
    } catch (e) {
      console.error("scheduleSave: ERROR:", e);
    }
  }, 2000);
}

function getCapsuleSnapshot() {
  const c = get(capsule);
  if (!c) return null;
  return {
    ...c,
    content: get(markdown),
    capsuleType: get(capsuleType),
    mediaItems: get(mediaItems),
    // todoItems NOT included in saveCapsule snapshot
    // They are managed individually via Native.addTodoItem etc.
    updatedAt: Date.now(),
  };
}

export async function flushPendingSave() {
  if (saveTimer) {
    clearTimeout(saveTimer);
    saveTimer = null;
  }
  const c = getCapsuleSnapshot();
  if (!c) return;
  const prev = get(serialized);
  const next = JSON.stringify(c);
  if (prev === next) return;
  serialized.set(next);
  await Native.saveCapsule(c);
}

let editorSubscriptions: (() => void)[] = [];

export function subscribeEditor() {
  unsubscribeEditor(); // clear any previous subscriptions first
  editorSubscriptions = [
    markdown.subscribe(() => scheduleSave()),
    capsuleType.subscribe(() => scheduleSave()),
    mediaItems.subscribe(() => scheduleSave()),
  ];
}

export function unsubscribeEditor() {
  editorSubscriptions.forEach(fn => fn());
  editorSubscriptions = [];
  // Clear pending save timer
  if (saveTimer) {
    clearTimeout(saveTimer);
    saveTimer = null;
  }
}
