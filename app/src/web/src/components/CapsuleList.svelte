<script lang="ts">
  import { filteredGroups, loadDates } from "../stores/capsuleStore";
  import CapsuleCard from "./CapsuleCard.svelte";

  function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr);
    const now = new Date();
    const yesterday = new Date(now);
    yesterday.setDate(yesterday.getDate() - 1);
    if (dateStr === now.toISOString().slice(0, 10)) return "Today";
    if (dateStr === yesterday.toISOString().slice(0, 10)) return "Yesterday";
    return d.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
  }

  function navToEditor(id: string) {
    location.hash = `#/editor/${id}`;
  }
</script>

<div data-testid="capsule-list">
{#each $filteredGroups as group (group.date)}
  <div class="date-section">
    <h3 class="date-header">{formatDateLabel(group.date)}</h3>
    {#each group.capsules as capsule (capsule.id)}
      <CapsuleCard {capsule} on:open={() => navToEditor(capsule.id)} on:deleted={loadDates} />
    {/each}
  </div>
{:else}
  <div class="empty" data-testid="empty-state">
    <p>No capsules yet.</p>
    <p class="hint">Press volume key to capture.</p>
  </div>
{/each}
</div>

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
  .empty { padding: 48px 24px; text-align: center; color: var(--md-secondary); }
  .hint { font-size: 13px; margin-top: 8px; color: var(--md-meta-muted); }
</style>
