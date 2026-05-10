<script lang="ts">
  import { searchQuery } from "../stores/capsuleStore";

  let value = "";
  $: searchQuery.set(value);
</script>

<div class="px-4 py-2 bg-background">
  <input
    type="search"
    bind:value
    placeholder="Search capsules..."
    class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
  />
</div>
