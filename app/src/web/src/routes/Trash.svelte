<script lang="ts">
  import { onMount } from "svelte";
  import { Native, type CapsuleListItemJson } from "../bridge/native";
  import { navigate } from "../stores/routeStore";

  // M14（β5 骨架 → C4 完整化）：回收站 #/trash 列表 / 恢复 / 彻底删除 / 30 天保留期
  let dates: { date: string; count: number }[] = [];
  let itemsByDate: Record<string, CapsuleListItemJson[]> = {};
  let loading = true;
  let busyId: string | null = null;

  onMount(async () => {
    try {
      dates = await Native.listArchivedDates();
      for (const d of dates) {
        const { items } = await Native.listArchivedItemsByDate(d.date);
        itemsByDate = { ...itemsByDate, [d.date]: items };
      }
    } catch (e) {
      console.error("load trash failed", e);
    } finally {
      loading = false;
    }
  });

  async function restore(id: string) {
    busyId = id;
    try {
      await Native.restoreCapsule(id);
      removeItem(id);
    } finally {
      busyId = null;
    }
  }

  async function purge(id: string) {
    busyId = id;
    try {
      await Native.permanentlyDeleteCapsule(id);
      removeItem(id);
    } finally {
      busyId = null;
    }
  }

  function removeItem(id: string) {
    const next: Record<string, CapsuleListItemJson[]> = {};
    for (const [date, arr] of Object.entries(itemsByDate)) {
      const filtered = arr.filter((i) => i.id !== id);
      if (filtered.length) next[date] = filtered;
    }
    itemsByDate = next;
    dates = dates
      .map((d) => ({ ...d, count: (itemsByDate[d.date] || []).length }))
      .filter((d) => d.count > 0);
  }

  function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr + "T00:00:00");
    return d.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
  }

  function goBack() {
    navigate("#/home");
  }
</script>

<div class="trash">
  <header class="top-bar">
    <button class="back-btn" on:click={goBack} aria-label="Back">←</button>
    <h1 class="title">回收站</h1>
    <span class="hint">保留 30 天后自动清理</span>
  </header>

  {#if loading}
    <div class="loading">Loading…</div>
  {:else if dates.length === 0}
    <div class="empty">回收站为空。</div>
  {:else}
    <div class="body">
      {#each dates as group (group.date)}
        <h3 class="date-header">{formatDateLabel(group.date)}</h3>
        {#each itemsByDate[group.date] || [] as item (item.id)}
          <div class="trash-row">
            <div class="trash-main">
              <p class="preview">{item.content.slice(0, 80)}</p>
              <span class="meta">{new Date(item.updatedAt).toLocaleString()} · {item.capsuleType}</span>
            </div>
            <div class="actions">
              <button class="action-btn" disabled={busyId === item.id} on:click={() => restore(item.id)}>恢复</button>
              <button class="action-btn danger" disabled={busyId === item.id} on:click={() => purge(item.id)}>彻底删除</button>
            </div>
          </div>
        {/each}
      {/each}
    </div>
  {/if}
</div>

<style>
  .trash {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
    overflow-y: auto;
  }
  .top-bar {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 16px;
    padding-top: max(16px, env(safe-area-inset-top));
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
    position: sticky;
    top: 0;
  }
  .back-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 20px;
    cursor: pointer;
  }
  .title { font-size: 18px; font-weight: 600; }
  .hint { font-size: 11px; color: var(--md-top-bar-fg); opacity: 0.7; margin-left: auto; }
  .body { padding: 8px 16px 32px; }
  .date-header {
    font-size: 13px;
    font-weight: 600;
    color: var(--md-secondary);
    padding: 12px 0 4px;
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }
  .trash-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    background: var(--md-paper);
    border-radius: 8px;
    padding: 10px 12px;
    margin: 4px 0;
  }
  .preview { font-size: 14px; color: var(--md-primary); }
  .meta { font-size: 11px; color: var(--md-secondary); }
  .actions { display: flex; gap: 6px; flex-shrink: 0; }
  .action-btn {
    border: 1px solid var(--md-divider);
    background: none;
    border-radius: 6px;
    padding: 4px 10px;
    font-size: 12px;
    cursor: pointer;
    color: var(--md-primary);
  }
  .action-btn.danger { color: #b3261e; border-color: rgba(179, 38, 30, 0.4); }
  .loading, .empty { padding: 48px 24px; text-align: center; color: var(--md-secondary); }
</style>
