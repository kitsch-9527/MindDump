<script lang="ts">
  import { filteredGroups, searchQuery, type DateGroup } from "../stores/capsuleStore";
  import { groupHomeSections, dateHeaderLabel, type HomeSection } from "../lib/grouping";
  import CapsuleCard from "./CapsuleCard.svelte";
  import { Native } from "../bridge/native";

  /** 当前渲染组（Home 通过 bind:groups 读取，用于驱动懒加载 sentinel）。 */
  export let groups: DateGroup[] = [];

  $: groups = $filteredGroups;

  // S3（D-10）：📌置顶独立分组置顶 → 今天 → 昨天 → 更早（组内 updatedAt DESC）
  let sections: HomeSection[] = [];
  $: sections = groupHomeSections($filteredGroups);

  function todayStr(): string {
    const d = new Date();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${d.getFullYear()}-${m}-${day}`;
  }

  async function togglePin(id: string) {
    try {
      await Native.togglePinned(id);
      // dataChanged 事件将驱动 store 增量刷新（main.ts 已接 mergeDataChanged）
    } catch (e) {
      console.error("togglePinned failed", e);
    }
  }

  function navToEditor(id: string) {
    location.hash = `#/editor/${id}`;
  }
</script>

{#each sections as section, si}
  {#if section.kind === "pinned"}
    <div class="date-section">
      <h3 class="date-header pinned-header">
        <svg class="pin-ic" viewBox="0 0 24 24" aria-hidden="true"><path d="M16 9V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z"/></svg>置顶
      </h3>
      {#each section.items as capsule (capsule.id)}
        <CapsuleCard {capsule} searchQuery={$searchQuery} on:open={() => navToEditor(capsule.id)} on:togglePin={() => togglePin(capsule.id)} />
      {/each}
    </div>
  {:else}
    <div class="date-section">
      <h3 class="date-header">{dateHeaderLabel(section.date, todayStr())}</h3>
      {#if section.items === null}
        <div class="date-loading" data-date-sentinel data-date={section.date}>加载中…</div>
      {:else}
        {#each section.items as capsule (capsule.id)}
          <CapsuleCard {capsule} searchQuery={$searchQuery} on:open={() => navToEditor(capsule.id)} on:togglePin={() => togglePin(capsule.id)} />
        {/each}
        {#if section.items.length === 0}
          <div class="date-empty" data-date-sentinel data-date={section.date}></div>
        {/if}
      {/if}
    </div>
  {/if}
{:else}
  <div class="empty">
    <p>还没有胶囊。</p>
    <p class="hint">长按音量键，说出第一个念头。</p>
  </div>
{/each}

<style>
  .date-section { margin-bottom: 16px; }
  .date-header {
    display: flex;
    align-items: center;
    gap: 5px;
    font: var(--md-t-titleL);
    color: var(--md-fg2);
    padding: 12px 16px 4px;
  }
  .pinned-header { color: var(--md-orange); }
  .pin-ic { width: 14px; height: 14px; fill: currentColor; flex: none; }
  .date-loading {
    padding: 12px 16px;
    font-size: 13px;
    color: var(--md-fg3);
  }
  .date-empty { min-height: 1px; }
  .empty { padding: 48px 24px; text-align: center; color: var(--md-fg2); }
  .hint { font-size: 13px; margin-top: 8px; color: var(--md-fg3); }
</style>
