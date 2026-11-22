import { derived, get, writable, type Readable } from "svelte/store";
import { Native } from "../bridge/native";
import type { CapsuleJson, MediaItemJson } from "../bridge/native";
import {
  addTaskLine,
  mergeTaskMarkers,
  moveTaskLine,
  parseTaskLines,
  removeTaskLine,
  setTaskDone,
  setTaskText,
} from "../lib/taskLines";

/**
 * 编辑器 store（25 号 X5–X7）。
 *
 * - 正文 `markdown` 是编辑器里唯一的可编辑内容状态；待办轨是它的派生视图（`todoItems`），
 *   轨卡操作 = 对正文施加任务行命令，不再有待办专用的 RPC，也没有正文 ⇄ 轨的反向同步回路。
 * - 保存带基线（`baseContent` = 上次与原生同步的正文）：库内正文被别处改过时原生拒绝，
 *   这里先合并再重试，不做盲写。
 * - 订阅 `dataChanged`：别的入口改了当前胶囊时，干净就重载，脏且只差任务标记就合并。
 */

/** 待办轨的一行。`local` = 「添加待办」点出来的空白占位行，纯界面态，不落库。 */
export type TodoRow = { text: string; completed: boolean; order: number; local?: boolean };

/** 逐字符输入但还没回写进正文的任务文本；`was` 是开始输入时这条任务行在正文里的文本。 */
interface PendingText {
  text: string;
  was: string;
}

interface TrackLocal {
  placeholder: boolean;
  pending: Record<number, PendingText>;
}

const EMPTY_TRACK: TrackLocal = { placeholder: false, pending: {} };

export const capsule = writable<CapsuleJson | null>(null);
export const markdown = writable("");
export const mediaItems = writable<MediaItemJson[]>([]);
export const capsuleType = writable<string>("BLUE");
export const contentMode = writable<string>("NOTE");
export const loading = writable(false);
export const saving = writable(false);
export const saveError = writable<string | null>(null);
/** 最近一次保存成功时刻（08 号 T2.2 状态行数据源）：本地派生，不进桥、不持久化。 */
export const lastSavedAt = writable<number | null>(null);

const trackLocal = writable<TrackLocal>(EMPTY_TRACK);

/** 待办轨 = parse(markdown) 的派生视图；只有 ORANGE 胶囊有待办（X9）。 */
export const todoItems: Readable<TodoRow[]> = derived(
  [markdown, capsuleType, trackLocal],
  ([$md, $type, $local]) => {
    if ($type !== "ORANGE") return [];
    const rows: TodoRow[] = parseTaskLines($md).map((t, order) => {
      const pending = $local.pending[order];
      return { text: pending ? pending.text : t.text, completed: t.done, order };
    });
    if ($local.placeholder) {
      rows.push({ text: "", completed: false, order: rows.length, local: true });
    }
    return rows;
  },
);

/** 轨卡逐字符输入 400ms 后回写正文：避免 vditor 逐键 setValue 抖动。 */
const TRACK_TEXT_DEBOUNCE_MS = 400;
const SAVE_DEBOUNCE_MS = 2000;
/** 等编辑器空闲的上限：10s 后无论如何先套用，避免外部变更被无限拖延。 */
const EDITOR_IDLE_MAX_POLLS = 100;

let currentId: string | null = null;
/** 上次与原生同步的状态：保存基线（X6）与「干净 / 脏」的判据。 */
let base = { content: "", type: "BLUE", mediaJson: "[]" };
/** 保存世代：resetEditor / loadCapsule 递增，使在途保存的成功回写失效。 */
let persistGen = 0;
let saveTimer: ReturnType<typeof setTimeout> | null = null;
let trackTextTimer: ReturnType<typeof setTimeout> | null = null;
let saveInFlight: Promise<void> | null = null;
let rerunAfterSave = false;

/** Editor.svelte 注册的编辑器组件桥。 */
export interface EditorBridge {
  /** 把组件里 ≤300ms 防抖的挂起输入立即派发进 store。 */
  flush: () => void;
  /** vditor 是否正在被输入（有焦点且刚敲过字）。 */
  isEditing: () => boolean;
}
let editorBridge: EditorBridge | null = null;

export function setEditorBridge(bridge: EditorBridge | null) {
  editorBridge = bridge;
}

function isDirty(): boolean {
  return (
    get(markdown) !== base.content ||
    get(capsuleType) !== base.type ||
    JSON.stringify(get(mediaItems)) !== base.mediaJson
  );
}

function mediaJsonOf(c: CapsuleJson): string {
  return JSON.stringify(c.mediaItems || []);
}

/** 以原生返回的胶囊为准，重置正文、类型、媒体与基线。 */
function adopt(c: CapsuleJson): void {
  capsule.set(c);
  markdown.set(c.content || "");
  capsuleType.set(c.capsuleType);
  contentMode.set(c.contentMode || "NOTE");
  mediaItems.set(c.mediaItems || []);
  trackLocal.set(EMPTY_TRACK);
  base = { content: c.content || "", type: c.capsuleType, mediaJson: mediaJsonOf(c) };
}

export async function loadCapsule(id: string) {
  loading.set(true);
  currentId = id;
  // 切换胶囊即清上一条的「已保存」时刻，避免状态行串显旧时间
  lastSavedAt.set(null);
  saveError.set(null);
  clearTimers();
  try {
    const c = await Native.getCapsule(id);
    if (currentId !== id) return; // await 期间又切了胶囊
    if (!c) {
      capsule.set(null);
      return;
    }
    adopt(c);
  } finally {
    if (currentId === id) loading.set(false);
  }
}

function clearTimers() {
  if (saveTimer) clearTimeout(saveTimer);
  if (trackTextTimer) clearTimeout(trackTextTimer);
  saveTimer = null;
  trackTextTimer = null;
}

function scheduleSave() {
  if (!currentId) return;
  if (saveTimer) clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    saveTimer = null;
    runPersist();
  }, SAVE_DEBOUNCE_MS);
}

function runPersist(): Promise<void> {
  if (saveInFlight) {
    // 同一时刻只跑一笔保存；在途的那笔结束后若仍是脏态会自己续跑
    rerunAfterSave = true;
    return saveInFlight;
  }
  const run = persistNow().finally(() => {
    saveInFlight = null;
    if (rerunAfterSave) {
      rerunAfterSave = false;
      runPersist();
    }
  });
  saveInFlight = run;
  return run;
}

async function persistNow(): Promise<void> {
  const id = currentId;
  if (!id || !get(capsule)) return;
  if (saveTimer) {
    clearTimeout(saveTimer);
    saveTimer = null;
  }
  // 无改动不保存（G6）
  if (!isDirty()) return;
  const gen = ++persistGen;
  const media = get(mediaItems);
  const mediaChanged = JSON.stringify(media) !== base.mediaJson;
  let content = get(markdown);
  let type = get(capsuleType);
  saving.set(true);
  saveError.set(null);
  try {
    for (let attempt = 0; ; attempt++) {
      try {
        const res: any = await Native.saveCapsule({
          id,
          content,
          capsuleType: type,
          // 媒体轨只在本地动过时才整体替换，避免拿旧快照覆盖别处的附件变化
          ...(mediaChanged ? { mediaItems: media } : {}),
          // 库内这条胶囊的录入方式原样带回：桥缺省会按 manual 落库，会抹掉 voice / mixed 归因
          inputMethod: get(capsule)?.inputMethod,
          baseContent: base.content,
        } as any);
        // 服务端 trim 过正文：基线必须是**落库原文**，否则下一次基线校验永远不等（vditor 的 getValue()
        // 带结尾换行，发出去的和存下来的就差一个 \n）。
        base = { content: typeof res?.content === "string" ? res.content : content, type, mediaJson: JSON.stringify(media) };
        if (gen === persistGen) lastSavedAt.set(Date.now());
        return;
      } catch (e: any) {
        if (!isConflict(e) || attempt >= 2) {
          if (isConflict(e)) describeDiff("save_conflict_unresolved", base.content, content, (await Native.getCapsule(id))?.content || "");
          throw e;
        }
        // 库内正文已被别处修改（X7 / C4）：取最新正文，只差任务标记就合并后以它为基线重试；
        // 其余差异保留本地编辑并报冲突（C3），不盲写。
        const previousBase = base.content;
        const theirs = await Native.getCapsule(id);
        if (!theirs) throw e;
        const latest = currentId === id ? get(markdown) : content;
        const merged = mergeTaskMarkers(previousBase, latest, theirs.content);
        if (merged === null) throw e;
        base = { ...base, content: theirs.content };
        content = merged;
        type = currentId === id ? get(capsuleType) : type;
        if (currentId === id && merged !== latest) markdown.set(merged);
      }
    }
  } catch (e: any) {
    saveError.set(String(e?.message || e));
  } finally {
    saving.set(false); // 同一时刻只有一笔保存在途，直接落回
  }
}

function isConflict(e: any): boolean {
  return String(e?.message || e) === "conflict_capsule_updated";
}

/** 正文等值比较：忽略行尾换行差异（vditor 的 getValue() 恒带一个结尾 \n，桥落库前会 trim）。 */
function sameBody(a: string, b: string): boolean {
  return a.replace(/\n+$/, "") === b.replace(/\n+$/, "");
}

/** 冲突诊断：只看结构（行数、首个不同的行号、任务行数），不打印正文内容。WebView 的 console 会进 logcat。 */
function describeDiff(label: string, baseText: string, mineText: string, theirsText: string): void {
  const b = baseText.split("\n");
  const m = mineText.split("\n");
  const t = theirsText.split("\n");
  let firstLocal = -1;
  for (let i = 0; i < Math.max(b.length, m.length); i++) {
    if (b[i] !== m[i]) {
      firstLocal = i;
      break;
    }
  }
  let firstTheirs = -1;
  for (let i = 0; i < Math.max(b.length, t.length); i++) {
    if (b[i] !== t[i]) {
      firstTheirs = i;
      break;
    }
  }
  console.warn(
    `[editor] ${label} base=${b.length}行 local=${m.length}行(${firstLocal >= 0 ? "首个差异@" + firstLocal : "同"}), ` +
      `theirs=${t.length}行(${firstTheirs >= 0 ? "首个差异@" + firstTheirs : "同"}), ` +
      `tasks=${parseTaskLines(baseText).length}/${parseTaskLines(mineText).length}/${parseTaskLines(theirsText).length}`,
  );
}

/** 立即保存：离开编辑器 / 页面隐藏 / 状态行重试。轨卡还没回写的输入先落进正文。 */
export function flushSaveNow() {
  if (saveTimer) {
    clearTimeout(saveTimer);
    saveTimer = null;
  }
  applyPendingTrackText();
  void runPersist();
}

// ── 待办轨：对正文施加任务行命令（25 号 §11.2）─────────────────────────────────

export async function addTodo(text: string) {
  if (!currentId) return;
  const trimmed = text.trim();
  if (!trimmed) {
    // 「添加待办」= 本地空白占位行；同屏只保留一个占位行
    trackLocal.update((t) => (t.placeholder ? t : { ...t, placeholder: true }));
    return;
  }
  markdown.update((md) => addTaskLine(md, trimmed));
}

export async function toggleTodo(index: number) {
  if (!currentId) return;
  const row = get(todoItems)[index];
  if (!row || row.local) return; // 占位行没有库内对应行
  applyPendingTrackText();
  markdown.update((md) => {
    const target = parseTaskLines(md)[index];
    return target ? setTaskDone(md, index, !target.done) : md;
  });
}

export async function updateTodoText(index: number, text: string) {
  if (!currentId) return;
  const row = get(todoItems)[index];
  if (!row) return;
  if (row.local) {
    // 占位行晋升：首个非空字符 → 正文追加一条任务行（追加在末尾，序号就是占位行的下标）
    if (!text.trim()) return;
    markdown.update((md) => addTaskLine(md, text));
    setPending(index, text, text.replace(/[\r\n]+/g, " ").trim()); // 与命令的清洗规则一致
    return;
  }
  // 普通行：本地即时显示，防抖后回写正文
  const current = parseTaskLines(get(markdown))[index];
  if (!current) return;
  setPending(index, text, current.text);
}

export async function removeTodo(index: number) {
  if (!currentId) return;
  const row = get(todoItems)[index];
  if (!row) return;
  if (row.local) {
    trackLocal.update((t) => ({ ...t, placeholder: false }));
    return;
  }
  applyPendingTrackText(); // 其他行的未回写输入先落定，序号才对得上
  markdown.update((md) => removeTaskLine(md, index));
}

export async function reorderTodos(from: number, to: number) {
  if (!currentId) return;
  const rows = get(todoItems);
  // 占位行在末尾，不参与拖拽：一旦离开末尾，「晋升 = 末尾追加」的序号对应就断了
  if (rows[from]?.local || rows[to]?.local) return;
  applyPendingTrackText();
  markdown.update((md) => moveTaskLine(md, from, to));
}

/** 轨卡输入框失焦时调用：未回写的输入立即落进正文并随下次保存持久化。 */
export function flushTrackText() {
  applyPendingTrackText();
}

function setPending(index: number, text: string, was: string) {
  trackLocal.update((t) => ({
    ...t,
    placeholder: false,
    pending: { ...t.pending, [index]: { text, was: t.pending[index]?.was ?? was } },
  }));
  if (trackTextTimer) clearTimeout(trackTextTimer);
  trackTextTimer = setTimeout(() => {
    trackTextTimer = null;
    applyPendingTrackText();
  }, TRACK_TEXT_DEBOUNCE_MS);
}

/** 把轨卡里未回写的输入写回正文；序号已漂移或文本被清空的这一笔放弃（正文为准）。 */
function applyPendingTrackText() {
  if (trackTextTimer) {
    clearTimeout(trackTextTimer);
    trackTextTimer = null;
  }
  const pending = get(trackLocal).pending;
  const entries = Object.entries(pending);
  if (entries.length === 0) return;
  markdown.update((md) => {
    let out = md;
    for (const [key, p] of entries) {
      const ordinal = Number(key);
      if (p.text.trim() === "") continue; // 桥同样拒绝空文本
      const current = parseTaskLines(out)[ordinal];
      if (!current || current.text !== p.was) continue;
      out = setTaskText(out, ordinal, p.text);
    }
    return out;
  });
  trackLocal.update((t) => ({ ...t, pending: {} }));
}

// ── 外部变更回流（25 号 X7）──────────────────────────────────────────────────

async function onDataChanged(payload: any) {
  const id = currentId;
  if (!id || !payload?.capsuleIds?.includes(id)) return;
  // 在途保存结束后再判定：它可能已经把基线推进了
  if (saveInFlight) await saveInFlight.catch(() => {});
  if (currentId !== id) return;
  const theirs = await Native.getCapsule(id);
  if (!theirs || currentId !== id) return;
  // 自己的保存回声，或与正文无关的变更（置顶、收藏、语音路径……）；行尾换行不算差异
  if (sameBody(theirs.content, base.content)) return;
  // 等编辑器空闲再动正文，避免把正在敲的字冲掉（R1）
  for (let i = 0; i < EDITOR_IDLE_MAX_POLLS && editorBridge?.isEditing(); i++) {
    await new Promise((r) => setTimeout(r, 100));
  }
  editorBridge?.flush();
  const local = get(markdown);
  if (sameBody(theirs.content, local)) {
    // 本地刚保存成功、回声晚到一步：只推进基线
    base = { content: theirs.content, type: theirs.capsuleType, mediaJson: mediaJsonOf(theirs) };
    return;
  }
  if (sameBody(local, base.content)) {
    adopt(theirs); // 干净：直接重载
    return;
  }
  const merged = mergeTaskMarkers(base.content, local, theirs.content);
  if (merged === null) {
    // 脏 + 外部有非标记改动：保留本地编辑，状态行提示冲突、可点重试（C3）
    describeDiff("dataChanged_unmergeable", base.content, local, theirs.content);
    saveError.set("conflict_capsule_updated");
    return;
  }
  base = { content: theirs.content, type: theirs.capsuleType, mediaJson: mediaJsonOf(theirs) };
  if (merged !== local) markdown.set(merged); // 仍是脏态 → 2s 后以外部正文为基线保存
}

Native.on("dataChanged", (payload) => void onDataChanged(payload));

// 页面隐藏（切后台、被别的应用盖住）前立即保存，不丢改动
if (typeof document !== "undefined") {
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) flushSaveNow();
  });
}

markdown.subscribe(() => scheduleSave());
capsuleType.subscribe(() => scheduleSave());
mediaItems.subscribe(() => scheduleSave());

export function resetEditor() {
  flushSaveNow();
  // 在途保存的成功回写按世代失效：reset 后 lastSavedAt 必须保持 null
  persistGen += 1;
  currentId = null;
  capsule.set(null);
  markdown.set("");
  mediaItems.set([]);
  capsuleType.set("BLUE");
  contentMode.set("NOTE");
  trackLocal.set(EMPTY_TRACK);
  saveError.set(null);
  lastSavedAt.set(null);
}
