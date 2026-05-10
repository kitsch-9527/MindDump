<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { MediaItemJson } from "../stores/capsuleStore";

  export let items: MediaItemJson[] = [];

  const dispatch = createEventDispatcher();
</script>

<div class="flex gap-2 p-3 overflow-x-auto border-t border-border">
  {#each items as item, idx}
    <div class="relative shrink-0">
      {#if item.mimeType.startsWith("image/")}
        <img src={item.uri} alt="" class="w-14 h-14 rounded-lg object-cover border border-border" />
      {:else if item.isVoice}
        <div class="w-14 h-14 rounded-lg border border-border bg-muted flex items-center justify-center text-2xl">🎤</div>
      {:else}
        <div class="w-14 h-14 rounded-lg border border-border bg-muted flex items-center justify-center text-2xl">📄</div>
      {/if}
      <button class="absolute -top-1.5 -right-1.5 w-5 h-5 rounded-full bg-destructive text-destructive-foreground border-none text-[10px] cursor-pointer flex items-center justify-center" on:click={() => dispatch("remove", idx)} aria-label="Remove">×</button>
    </div>
  {/each}
  <button class="w-14 h-14 rounded-lg border-2 border-dashed border-border bg-transparent text-muted-foreground text-2xl cursor-pointer shrink-0 hover:bg-muted/50 flex items-center justify-center" on:click={() => dispatch("add")}>+</button>
</div>
