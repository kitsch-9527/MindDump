<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { MediaItemJson } from "../stores/capsuleStore";

  export let items: MediaItemJson[] = [];

  const dispatch = createEventDispatcher();
</script>

<div class="tray">
  {#each items as item, idx}
    <div class="thumb-wrapper">
      {#if item.mimeType.startsWith("image/")}
        <img src={item.uri} alt="" class="thumb" />
      {:else if item.mimeType.startsWith("audio/")}
        <div class="thumb voice">🎤</div>
      {:else}
        <div class="thumb file">📄</div>
      {/if}
      <button class="thumb-remove" on:click={() => dispatch("remove", idx)} aria-label="Remove">×</button>
    </div>
  {/each}
  <button class="add-btn" on:click={() => dispatch("add")}>+</button>
</div>

<style>
  .tray {
    display: flex;
    gap: 8px;
    padding: 12px 16px;
    overflow-x: auto;
    border-top: 1px solid var(--md-divider);
  }
  .thumb-wrapper { position: relative; flex-shrink: 0; }
  .thumb {
    width: 56px;
    height: 56px;
    border-radius: 8px;
    object-fit: cover;
    border: 1px solid var(--md-divider);
  }
  .thumb.voice, .thumb.file {
    display: flex;
    align-items: center;
    justify-content: center;
    background: var(--md-meta-bar);
    font-size: 24px;
  }
  .thumb-remove {
    position: absolute;
    top: -6px;
    right: -6px;
    width: 20px;
    height: 20px;
    border-radius: 50%;
    background: var(--md-error);
    color: #fff;
    border: none;
    font-size: 12px;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .add-btn {
    width: 56px;
    height: 56px;
    border-radius: 8px;
    border: 2px dashed var(--md-divider);
    background: none;
    color: var(--md-secondary);
    font-size: 24px;
    cursor: pointer;
    flex-shrink: 0;
  }
</style>
