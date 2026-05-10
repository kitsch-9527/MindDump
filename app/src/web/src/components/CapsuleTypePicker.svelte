<script lang="ts">
  import { createEventDispatcher } from "svelte";

  export let compact: boolean = false;
  export let selected: string = "ALL";

  const dispatch = createEventDispatcher();
  const types = ["ALL", "RED", "ORANGE", "BLUE", "GREEN", "YELLOW"];

  type ColorMap = Record<string, string>;
  const chipColors: ColorMap = {
    ALL: "bg-secondary text-secondary-foreground",
    RED: "bg-[var(--md-red)] text-white",
    ORANGE: "bg-[var(--md-orange)] text-white",
    BLUE: "bg-[var(--md-blue)] text-white",
    GREEN: "bg-[var(--md-green)] text-white",
    YELLOW: "bg-[var(--md-yellow)] text-white",
  };

  function select(t: string) {
    dispatch("change", t);
  }
</script>

<div class="flex gap-1.5 px-4 py-2 overflow-x-auto {compact ? 'px-2 py-1' : ''}">
  {#each types as t}
    <button
      class="inline-flex items-center rounded-full px-3 py-1.5 text-xs font-semibold whitespace-nowrap border-none cursor-pointer transition-all {chipColors[t]} {selected === t ? 'opacity-100 ring-2 ring-ring ring-offset-1' : 'opacity-60 hover:opacity-85'}"
      on:click={() => select(t)}
    >
      {t === "ALL" ? "All" : t}
    </button>
  {/each}
</div>
