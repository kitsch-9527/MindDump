import { writable, derived, get } from "svelte/store";
import { Native } from "../bridge/native";
import type { CapsuleListItemJson } from "../bridge/native";

export type { CapsuleListItemJson, TodoItemJson, MediaItemJson } from "../bridge/native";

/** 单个日期组：日期 + 服务端计数 + 懒加载的胶囊列表 + 缓存时间戳。 */
export interface DateGroup {
  date: string;
  count: number;
  /** null = 尚未懒加载。 */
  capsules: CapsuleListItemJson[] | null;
  fetchedAt: number;
}

/** store TTL：超过后重新拉取该日期组（β2）。 */
const DATE_TTL_MS = 30_000;

export const dateGroups = writable<DateGroup[]>([]);
export const loading = writable(false);
export const typeFilter = writable<string>("ALL");
export const searchQuery = writable("");

/** 首屏加载的日期组数量（04 号懒加载：首屏 3 组 + 视口加载）。 */
export const FIRST_SCREEN_GROUPS = 3;

/** 全文搜索结果 id（capsuleStore 与浮层共用一套搜索入口）。 */
export const searchHitIds = writable<string[] | null>(null);

let searchDebounce: ReturnType<typeof setTimeout> | null = null;

export const filteredGroups = derived(
  [dateGroups, searchQuery, typeFilter, searchHitIds],
  ([$groups, $query, $typeFilter, $hitIds]) => {
    let result = $groups;
    if ($typeFilter !== "ALL") {
      // 未加载组（capsules=null）按计数保留；已加载组按类型过滤
      result = result
        .map((g) =>
          g.capsules
            ? { ...g, capsules: g.capsules.filter((c) => c.capsuleType === $typeFilter) }
            : g,
        )
        .filter((g) => g.capsules === null || g.capsules.length > 0);
    }
    if ($query.trim()) {
      const q = $query.toLowerCase();
      const hitIds = $hitIds;
      result = result
        .map((g) => ({
          ...g,
          capsules:
            g.capsules?.filter((c) => {
              if (hitIds && !hitIds.includes(c.id)) return false;
              return (
                c.content.toLowerCase().includes(q) ||
                c.tags.some((t) => t.toLowerCase().includes(q))
              );
            }) ?? null,
        }))
        .filter((g) => g.capsules === null || g.capsules.length > 0);
    }
    return result;
  },
);

/** 首屏：日期聚合（含计数），保留已缓存的胶囊列表（β2 不闪跳）。 */
export async function loadDates() {
  loading.set(true);
  try {
    const dates = await Native.listDates();
    const prev = get(dateGroups);
    const prevByDate = new Map(prev.map((g) => [g.date, g]));
    dateGroups.set(
      dates.map(({ date, count }) => {
        const cached = prevByDate.get(date);
        return cached
          ? { ...cached, count }
          : { date, count, capsules: null, fetchedAt: 0 };
      }),
    );
  } finally {
    loading.set(false);
  }
}

function isStale(group: DateGroup): boolean {
  return group.capsules === null || Date.now() - group.fetchedAt > DATE_TTL_MS;
}

/** β2：懒加载单个日期组（带 TTL；已加载且新鲜则跳过）。 */
export async function loadCapsulesForDate(date: string, opts: { force?: boolean } = {}) {
  const group = get(dateGroups).find((g) => g.date === date);
  if (!group) return;
  if (!opts.force && !isStale(group)) return;
  try {
    const { items, hasMore } = await Native.listItemsByDate(date, { limit: Math.max(20, group.count) });
    dateGroups.update((groups) =>
      groups.map((g) => (g.date === date ? { ...g, capsules: items, fetchedAt: Date.now(), count: hasMore ? g.count : items.length } : g)),
    );
  } catch (e) {
    console.error("Failed to load capsules for date", date, e);
  }
}

/** α4 增量 merge：dataChanged {reason, capsuleIds?, dates?} → 只失效受影响日期。 */
export function mergeDataChanged(payload: { reason?: string; capsuleIds?: string[]; dates?: string[] }) {
  const reason = payload.reason || "";
  if (reason === "openDetail") return;
  // 日期聚合始终重拉：新日期组（首条胶囊/跨日）必须进入 groups；
  // loadDates 保留已缓存胶囊列表（prevByDate 合并），列表不闪跳。
  void loadDates();
  if (payload.dates && payload.dates.length > 0) {
    const affected = new Set(payload.dates);
    dateGroups.update((groups) =>
      groups.map((g) => (affected.has(g.date) ? { ...g, capsules: null, fetchedAt: 0 } : g)),
    );
    // 未加载的新日期组由 loadDates 建组后，首屏/视口懒加载接管；
    // 已缓存组立即强制重拉（保存单条不重置列表 —— 只重拉受影响日期）
    for (const d of payload.dates) {
      void loadCapsulesForDate(d, { force: true });
    }
  }
}

/** 全文搜索（FTS 优先、LIKE 回落；搜索词变化 250ms 防抖）。 */
export function setSearchQuery(q: string) {
  searchQuery.set(q);
  if (searchDebounce) clearTimeout(searchDebounce);
  const query = q.trim();
  if (!query) {
    searchHitIds.set(null);
    return;
  }
  searchDebounce = setTimeout(async () => {
    try {
      const { ids } = await Native.searchCapsules(query);
      searchHitIds.set(ids);
    } catch {
      searchHitIds.set(null);
    }
  }, 250);
}
