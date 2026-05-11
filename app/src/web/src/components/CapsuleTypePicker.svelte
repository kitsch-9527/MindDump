<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import { capsuleDisplayLabel } from "../stores/capsuleStore";

  export let compact: boolean = false;
  export let selected: string = "ALL";

  const dispatch = createEventDispatcher();
  const types = ["ALL", "RED", "ORANGE", "BLUE", "GREEN", "PURPLE"];

  function select(t: string) {
    dispatch("change", t);
  }
</script>

<div class="type-picker" class:compact>
  {#each types as t}
    <button
      class="type-chip md-chip-{t.toLowerCase()}"
      class:active={selected === t}
      on:click={() => select(t)}
    >
      {t === "ALL" ? "全部" : capsuleDisplayLabel(t)}
    </button>
  {/each}
</div>

<style>
  .type-picker {
    display: flex;
    gap: 6px;
    padding: 8px 16px;
    overflow-x: auto;
    background: var(--md-canvas);
  }
  .type-picker.compact { padding: 4px 8px; }
  .type-chip {
    padding: 6px 14px;
    border: none;
    border-radius: 20px;
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
    white-space: nowrap;
    transition: opacity var(--md-duration-fast) var(--md-ease-standard);
  }
  .type-chip:not(.active) { opacity: 0.5; }
</style>
