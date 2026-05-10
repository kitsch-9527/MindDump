<script lang="ts">
  import { filteredGroups } from "../stores/capsuleStore";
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

{#each $filteredGroups as group (group.date)}
  <div class="mb-4">
    <h3 class="text-xs font-semibold text-muted-foreground uppercase tracking-wide px-4 pb-1">{formatDateLabel(group.date)}</h3>
    {#each group.capsules as capsule (capsule.id)}
      <CapsuleCard {capsule} on:open={() => navToEditor(capsule.id)} />
    {/each}
  </div>
{:else}
  <div class="px-6 py-12 text-center text-muted-foreground">
    <p>No capsules yet.</p>
    <p class="text-xs mt-2 text-muted-foreground/70">Press volume key to capture.</p>
  </div>
{/each}
