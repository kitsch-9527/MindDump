import { writable, derived, get } from "svelte/store";
import { Native } from "../bridge/native";
import type { CapsuleListItemJson } from "../bridge/native";
import { filterCapsules } from "../lib/grouping";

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
    // S3（D-10）：过滤逻辑收敛到 lib/filterCapsules 纯函数（类型 × FTS 命中 × 文本，AND）；
    // 未加载组（capsules=null）原样保留，由懒加载接管。
    let result = $groups;
    if ($typeFilter !== "ALL" || $query.trim()) {
      result = result.map((g) =>
        g.capsules
          ? { ...g, capsules: filterCapsules(g.capsules, { type: $typeFilter, hitIds: $hitIds, query: $query }) }
          : g,
      ).filter((g) => g.capsules === null || g.capsules.length > 0);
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

// ── 主页滑删（docs/设计/ui/主页-滑动删除-ui设计与逻辑.html §04）──────────────

/** 滑删乐观更新：立即从本地日期组移除该胶囊（权威态由 deleteCapsule + dataChanged 收敛）。
 *  返回被移除的缓存项与其日期组，供「撤销」原位回插；未命中返回 null。 */
export function removeCapsuleLocal(id: string): { item: CapsuleListItemJson; date: string } | null {
  const groups = get(dateGroups);
  for (const g of groups) {
    const arr = g.capsules;
    if (!arr) continue;
    const item = arr.find((c) => c.id === id);
    if (!item) continue;
    dateGroups.set(
      groups.map((gg) =>
        gg.date === g.date
          ? { ...gg, capsules: arr.filter((c) => c.id !== id), count: Math.max(0, gg.count - 1) }
          : gg,
      ),
    );
    return { item, date: g.date };
  }
  return null;
}

/** 撤销滑删：立即把缓存项插回原日期组（渲染排序由 lib/grouping 统一处理）。
 *  权威态由调用方 `Native.restoreCapsule` 后的 force 重拉收敛。 */
export function reinsertCapsuleLocal(item: CapsuleListItemJson, date: string): void {
  dateGroups.update((groups) =>
    groups.map((g) => {
      if (g.date !== date || !g.capsules) return g;
      if (g.capsules.some((c) => c.id === item.id)) return g;
      return { ...g, capsules: [...g.capsules, item], count: g.count + 1 };
    }),
  );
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
