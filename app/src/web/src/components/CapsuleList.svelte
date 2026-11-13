<script lang="ts">
  import { filteredGroups, type DateGroup } from "../stores/capsuleStore";
  import CapsuleCard from "./CapsuleCard.svelte";

  /** 当前渲染组（Home 通过 bind:groups 读取，用于驱动懒加载 sentinel）。 */
  export let groups: DateGroup[] = [];

  $: groups = $filteredGroups;

  export function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr + "T00:00:00");
    const now = new Date();
    const todayStr = formatDateStr(now);
    const yesterday = new Date(now);
    yesterday.setDate(yesterday.getDate() - 1);
    if (dateStr === todayStr) return "Today";
    if (dateStr === formatDateStr(yesterday)) return "Yesterday";
    return d.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
  }

  function formatDateStr(d: Date): string {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function navToEditor(id: string) {
    location.hash = `#/editor/${id}`;
  }
</script>

{#each $filteredGroups as group (group.date)}
  <div class="date-section">
    <h3 class="date-header">{formatDateLabel(group.date)}</h3>
    {#if group.capsules === null}
      <div class="date-loading" data-date-sentinel data-date={group.date}>Loading…</div>
    {:else}
      {#each group.capsules as capsule (capsule.id)}
        <CapsuleCard {capsule} on:open={() => navToEditor(capsule.id)} />
      {/each}
      {#if group.capsules.length === 0}
        <div class="date-empty" data-date-sentinel data-date={group.date}></div>
      {/if}
    {/if}
  </div>
{:else}
  <div class="empty">
    <p>No capsules yet.</p>
    <p class="hint">Press volume key to capture.</p>
  </div>
{/each}

<style>
  .date-section { margin-bottom: 16px; }
  .date-header {
    font-size: 13px;
    font-weight: 600;
    color: var(--md-secondary);
    padding: 8px 16px 4px;
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }
  .date-loading {
    padding: 12px 16px;
    font-size: 13px;
    color: var(--md-secondary);
  }
  .date-empty { min-height: 1px; }
  .empty { padding: 48px 24px; text-align: center; color: var(--md-secondary); }
  .hint { font-size: 13px; margin-top: 8px; color: var(--md-meta-muted); }
</style>
