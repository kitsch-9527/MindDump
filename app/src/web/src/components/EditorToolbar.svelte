<script lang="ts">
  import { createEventDispatcher } from "svelte";

  const dispatch = createEventDispatcher();
</script>

<div class="flex items-center gap-3 px-4 pt-[max(12px,env(safe-area-inset-top))] pb-3 bg-primary text-primary-foreground">
  <button class="bg-transparent border-none text-primary-foreground text-lg cursor-pointer p-1.5 rounded-md hover:bg-white/15 min-w-[44px] min-h-[44px] flex items-center justify-center" on:click={() => dispatch("back")} aria-label="Back">←</button>
  <span class="flex-1 text-center font-semibold text-base">Edit</span>
  <div class="flex gap-1">
    <button class="bg-transparent border-none text-primary-foreground text-lg cursor-pointer p-1.5 rounded-md hover:bg-white/15 min-w-[44px] min-h-[44px]" on:click={() => dispatch("attach")} aria-label="Attach">📎</button>
    <button class="bg-[var(--md-blue)] text-white border-none text-sm font-semibold cursor-pointer px-4 py-1.5 rounded-lg min-w-[44px] min-h-[44px]" on:click={() => dispatch("done")} aria-label="Done">Done</button>
  </div>
</div>
