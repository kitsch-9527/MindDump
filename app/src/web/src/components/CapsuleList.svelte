<script lang="ts">
  import { filteredGroups, removeCapsuleFromGroups } from "../stores/capsuleStore";
  import { Native } from "../bridge/native";
  import CapsuleCard from "./CapsuleCard.svelte";

  let swipedId: string | null = null;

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
    if (swipedId) return;
    location.hash = `#/editor/${id}`;
  }

  function handleSwipeOpen(id: string) {
    swipedId = id;
  }

  function handleSwipeClose() {
    swipedId = null;
  }

  function handleDelete(id: string) {
    Native.deleteCapsule(id);
    removeCapsuleFromGroups(id);
    swipedId = null;
  }
</script>

{#each $filteredGroups as group (group.date)}
  <div class="mb-4">
    <h3 class="text-xs font-semibold text-muted-foreground uppercase tracking-wide px-4 pb-1">{formatDateLabel(group.date)}</h3>
    {#each group.capsules as capsule (capsule.id)}
      <CapsuleCard
        {capsule}
        {swipedId}
        on:open={() => navToEditor(capsule.id)}
        on:swipeOpen={(e) => handleSwipeOpen(e.detail)}
        on:swipeClose={handleSwipeClose}
        on:delete={(e) => handleDelete(e.detail)}
      />
    {/each}
  </div>
{:else}
  <div class="px-6 py-12 text-center text-muted-foreground">
    <p>No capsules yet.</p>
    <p class="text-xs mt-2 text-muted-foreground/70">Press volume key to capture.</p>
  </div>
{/each}
