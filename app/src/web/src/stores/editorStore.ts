import { writable, get } from "svelte/store";
import { Native } from "../bridge/native";
import type { CapsuleJson, TodoItemJson, MediaItemJson } from "../bridge/native";
import { isTodoLine, rewriteTodoLine } from "../lib/todomd";

export const capsule = writable<CapsuleJson | null>(null);
export const markdown = writable("");
export const todoItems = writable<TodoItemJson[]>([]);
export const mediaItems = writable<MediaItemJson[]>([]);
export const capsuleType = writable<string>("BLUE");
export const contentMode = writable<string>("NOTE");
export const loading = writable(false);
export const saving = writable(false);
export const saveError = writable<string | null>(null);

let saveTimer: ReturnType<typeof setTimeout> | null = null;
let currentId: string | null = null;

/** α2/C-1+C-2 修复：getCapsule 聚合真实 todo/media。 */
export async function loadCapsule(id: string) {
  loading.set(true);
  currentId = id;
  try {
    const c = await Native.getCapsule(id);
    if (!c) {
      capsule.set(null);
      return;
    }
    capsule.set(c);
    markdown.set(c.content || "");
    todoItems.set((c.todoItems || []).map((t, i) => ({ ...t, order: t.order ?? i })));
    mediaItems.set(c.mediaItems || []);
    capsuleType.set(c.capsuleType);
    contentMode.set(c.contentMode || "NOTE");
  } finally {
    loading.set(false);
  }
}

const serialized = writable("");

/** flush-on-leave（05 号）：离开编辑器 / 页面隐藏前立即保存，不丢改动。 */
export function flushSaveNow() {
  if (saveTimer) {
    clearTimeout(saveTimer);
    saveTimer = null;
  }
  void persistNow();
}

function scheduleSave() {
  if (!currentId) return;
  if (saveTimer) clearTimeout(saveTimer);
  saveTimer = setTimeout(() => void persistNow(), 2000);
}

async function persistNow() {
  const snapshot = getCapsuleSnapshot();
  if (!snapshot) return;
  const next = JSON.stringify(snapshot);
  if (next === get(serialized)) return;
  serialized.set(next);
  saving.set(true);
  saveError.set(null);
  try {
    await Native.saveCapsule({
      id: snapshot.id || undefined,
      content: snapshot.content,
      capsuleType: snapshot.capsuleType,
      todoItems: snapshot.todoItems,
      mediaItems: snapshot.mediaItems,
      attributionSource: snapshot.attributionSource ?? undefined,
      source: snapshot.source,
    } as any);
  } catch (e: any) {
    saveError.set(String(e?.message || e));
  } finally {
    saving.set(false);
  }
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
mediaItems.subscribe(() => scheduleSave());

// ── todo 轨道（α2/C-2+C-4 修复：原生即时落库，不再硬编码 ORANGE） ────────────────

/**
 * 双轨收敛（05 §6.5 / D-12）：待办轨道变更后把正文里的任务行同步为相同状态。
 * 以「第 k 个任务行 ↔ 第 k 条待办」按序对应；增行插入末尾任务行之后，删行移除多余任务行。
 * 400ms 防抖：待办文本输入逐字符触发时避免 vditor 反复 setValue 抖动。
 */
let todoSyncTimer: ReturnType<typeof setTimeout> | null = null;

function scheduleTodoMarkdownSync() {
  if (todoSyncTimer) clearTimeout(todoSyncTimer);
  todoSyncTimer = setTimeout(() => {
    todoSyncTimer = null;
    syncTodoMarkdownNow();
  }, 400);
}

function syncTodoMarkdownNow() {
  const md = get(markdown);
  const items = get(todoItems);
  const lines = md.split("\n");
  const taskLineIdx: number[] = [];
  lines.forEach((l, i) => {
    if (isTodoLine(l)) taskLineIdx.push(i);
  });
  const out = [...lines];
  // 1) 同步已有任务行（文本 + 勾选态）
  items.forEach((t, k) => {
    const li = taskLineIdx[k];
    if (li !== undefined && t.text) out[li] = rewriteTodoLine(out[li], t.text, t.completed);
  });
  // 2) 新增待办 → 追加任务行
  if (items.length > taskLineIdx.length) {
    const insertAt = taskLineIdx.length ? taskLineIdx[taskLineIdx.length - 1] + 1 : out.length;
    const extra = items
      .slice(taskLineIdx.length)
      .filter((t) => t.text.trim())
      .map((t) => `- [${t.completed ? "x" : " "}] ${t.text}`);
    out.splice(insertAt, 0, ...extra);
  }
  // 3) 待办减少 → 移除多余任务行（从后往前删）
  if (items.length < taskLineIdx.length) {
    taskLineIdx.slice(items.length).sort((a, b) => b - a).forEach((i) => out.splice(i, 1));
  }
  const next = out.join("\n");
  if (next !== md) markdown.set(next);
}

export async function addTodo(text: string) {
  if (!currentId || !text.trim()) return;
  todoItems.update((items) => [...items, { text: "", completed: false, order: items.length }]);
  try {
    await Native.addTodoItem(currentId, text.trim());
    const { items: fresh } = await Native.getTodoItems(currentId);
    todoItems.set(fresh.map((t, i) => ({ ...t, order: t.order ?? i })));
    scheduleTodoMarkdownSync();
  } catch (e) {
    todoItems.update((items) => items.slice(0, -1));
    console.error("addTodo failed", e);
  }
}

export async function toggleTodo(index: number) {
  if (!currentId) return;
  todoItems.update((items) =>
    items.map((t, i) => (i === index ? { ...t, completed: !t.completed } : t)),
  );
  try {
    await Native.toggleTodoItem(currentId, index);
    scheduleTodoMarkdownSync();
  } catch (e) {
    console.error("toggleTodo failed", e);
  }
}

export async function updateTodoText(index: number, text: string) {
  if (!currentId) return;
  todoItems.update((items) => items.map((t, i) => (i === index ? { ...t, text } : t)));
  try {
    await Native.updateTodoItem(currentId, index, text);
    scheduleTodoMarkdownSync();
  } catch (e) {
    console.error("updateTodo failed", e);
  }
}

export async function removeTodo(index: number) {
  if (!currentId) return;
  const removed = get(todoItems)[index];
  todoItems.update((items) => items.filter((_, i) => i !== index));
  try {
    await Native.deleteTodoItem(currentId, index);
    scheduleTodoMarkdownSync();
  } catch (e) {
    if (removed) todoItems.update((items) => [...items.slice(0, index), removed, ...items.slice(index)]);
    console.error("removeTodo failed", e);
  }
}

export async function reorderTodos(from: number, to: number) {
  if (!currentId) return;
  todoItems.update((items) => {
    const copy = [...items];
    const [moved] = copy.splice(from, 1);
    copy.splice(to, 0, moved);
    return copy.map((t, i) => ({ ...t, order: i }));
  });
  try {
    await Native.reorderTodoItems(currentId, from, to);
    scheduleTodoMarkdownSync();
  } catch (e) {
    console.error("reorderTodos failed", e);
  }
}

export function resetEditor() {
  flushSaveNow();
  currentId = null;
  capsule.set(null);
  markdown.set("");
  todoItems.set([]);
  mediaItems.set([]);
  capsuleType.set("BLUE");
  contentMode.set("NOTE");
  saveError.set(null);
}
