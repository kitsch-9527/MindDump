/**
 * D-10：Home 分组与过滤纯逻辑。
 * 分组 = 📌置顶（跨日提取，置顶显示）→ 今天 → 昨天 → 更早（日期倒序）。
 * 过滤 = 类型 × FTS 命中 id × 本地文本（content+tags），叠加 AND。
 */
import type { CapsuleListItemJson } from "../bridge/native";

export interface DateGroupLike {
  date: string;
  capsules: CapsuleListItemJson[] | null;
}

export type HomeSection =
  | { kind: "pinned"; items: CapsuleListItemJson[] }
  | { kind: "date"; date: string; items: CapsuleListItemJson[] | null };

export function groupHomeSections(groups: DateGroupLike[]): HomeSection[] {
  const pinned: CapsuleListItemJson[] = [];
  const dateSections: HomeSection[] = groups.map((g) => {
    if (!g.capsules) return { kind: "date" as const, date: g.date, items: null };
    const [pin, rest] = partitionPinned(g.capsules);
    pinned.push(...pin);
    return { kind: "date" as const, date: g.date, items: rest };
  });
  // 日期组倒序（健壮性：不依赖上游顺序约定）
  dateSections.sort((a, b) => {
    const da = a.kind === "date" ? a.date : "";
    const db = b.kind === "date" ? b.date : "";
    return db.localeCompare(da);
  });
  if (pinned.length === 0) return dateSections;
  return [{ kind: "pinned", items: pinned }, ...dateSections];
}

function partitionPinned(items: CapsuleListItemJson[]): [CapsuleListItemJson[], CapsuleListItemJson[]] {
  const pin: CapsuleListItemJson[] = [];
  const rest: CapsuleListItemJson[] = [];
  for (const it of items) {
    if (it.isPinned) pin.push(it);
    else rest.push(it);
  }
  rest.sort((a, b) => b.updatedAt - a.updatedAt);
  pin.sort((a, b) => b.updatedAt - a.updatedAt);
  return [pin, rest];
}

export interface FilterOptions {
  type?: string;
  hitIds?: string[] | null;
  query?: string;
}

export function filterCapsules(items: CapsuleListItemJson[], opts: FilterOptions): CapsuleListItemJson[] {
  const type = opts.type && opts.type !== "ALL" ? opts.type : null;
  const hitIds = opts.hitIds ? new Set(opts.hitIds) : null;
  const q = (opts.query || "").trim().toLowerCase();
  return items.filter((c) => {
    if (type && c.capsuleType !== type) return false;
    if (hitIds && !hitIds.has(c.id)) return false;
    if (q) {
      const inContent = c.content.toLowerCase().includes(q);
      const inTags = c.tags.some((t) => t.toLowerCase().includes(q));
      if (!inContent && !inTags) return false;
    }
    return true;
  });
}

/** 日期头：今天 / 昨天 / 本地化日期（04 §3）。 */
export function dateHeaderLabel(date: string, today: string): string {
  if (date === today) return "今天";
  const yesterday = shiftDay(today, -1);
  if (date === yesterday) return "昨天";
  const [, m, d] = date.split("-");
  return `${Number(m)}月${Number(d)}日`;
}

function shiftDay(iso: string, days: number): string {
  const dt = new Date(`${iso}T00:00:00`);
  dt.setDate(dt.getDate() + days);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${dt.getFullYear()}-${p(dt.getMonth() + 1)}-${p(dt.getDate())}`;
}
