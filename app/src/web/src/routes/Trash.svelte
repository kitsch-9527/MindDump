<script lang="ts">
  import { onMount } from "svelte";
  import { Native, type CapsuleListItemJson } from "../bridge/native";
  import { navigate } from "../stores/routeStore";

  // M14（β5 骨架 → C4 完整化）：回收站 #/trash 列表 / 恢复 / 彻底删除 / 30 天保留期
  let dates: { date: string; count: number }[] = [];
  let itemsByDate: Record<string, CapsuleListItemJson[]> = {};
  let loading = true;
  let busyId: string | null = null;

  onMount(() => {
    void reload();
    // 保活路由不重挂载：订阅 dataChanged（他处删除/恢复/彻底删除后回收站同步刷新）
    const unsub = Native.on("dataChanged", () => void reload());
    return () => unsub();
  });

  async function reload() {
    try {
      dates = await Native.listArchivedDates();
      const next: Record<string, CapsuleListItemJson[]> = {};
      for (const d of dates) {
        const { items } = await Native.listArchivedItemsByDate(d.date);
        next[d.date] = items;
      }
      itemsByDate = next;
    } catch (e) {
      console.error("load trash failed", e);
    } finally {
      loading = false;
    }
  }

  async function restore(id: string) {
    busyId = id;
    try {
      await Native.restoreCapsule(id);
      removeItem(id);
    } finally {
      busyId = null;
    }
  }

  // TR-2：彻底删除不可逆 → 必须二次确认（destructive 弹层）
  let confirmId: string | null = null;

  function requestPurge(id: string) {
    confirmId = id;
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
    confirmId = null;
  }

  function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr + "T00:00:00");
    const week = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"][d.getDay()];
    return `${d.getMonth() + 1}月${d.getDate()}日 ${week}`;
  }

  /** 回收站行内时间（24 小时制，避免中文界面混入 AM/PM）。 */
  function formatClock(ts: number): string {
    const d = new Date(ts);
    const p = (n: number) => String(n).padStart(2, "0");
    return `${d.getMonth() + 1}月${d.getDate()}日 ${p(d.getHours())}:${p(d.getMinutes())}`;
  }

  function goBack() {
    navigate("#/home");
  }
</script>

<div class="trash">
  <header class="top-bar">
    <button class="back-btn" on:click={goBack} aria-label="返回">←</button>
    <h1 class="title">回收站</h1>
    <span class="hint">保留 30 天后自动清理</span>
  </header>

  {#if loading}
    <div class="loading">加载中…</div>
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
              <span class="meta">{formatClock(item.updatedAt)} · {item.capsuleType}</span>
            </div>
            <div class="actions">
              <button class="action-btn" disabled={busyId === item.id} on:click={() => restore(item.id)}>恢复</button>
              <button class="action-btn danger" disabled={busyId === item.id} on:click={() => requestPurge(item.id)}>彻底删除</button>
            </div>
          </div>
        {/each}
      {/each}
    </div>
  {/if}

  {#if confirmId}
    <div class="confirm-mask" role="dialog" aria-modal="true" aria-label="彻底删除确认">
      <div class="confirm-sheet">
        <h4>彻底删除这条胶囊？</h4>
        <p>将永久删除正文、待办、附件与录音，<b>不可恢复</b>。</p>
        <div class="confirm-actions">
          <button class="action-btn" on:click={() => (confirmId = null)}>取消</button>
          <button class="action-btn danger solid" disabled={busyId === confirmId} on:click={() => purge(confirmId)}>彻底删除</button>
        </div>
      </div>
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
  /* 长正文（无空格长串/markdown 图片链接）不得挤出操作按钮：主列可收缩 + 省略 */
  .trash-main { flex: 1 1 auto; min-width: 0; }
  .preview {
    font-size: 14px;
    color: var(--md-primary);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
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
