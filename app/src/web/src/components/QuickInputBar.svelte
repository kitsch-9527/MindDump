<script lang="ts">
  import { createEventDispatcher } from "svelte";

  export let value: string = "";
  const dispatch = createEventDispatcher();
  let inputEl: HTMLInputElement;

  export function focus() { inputEl?.focus(); }

  function onSubmit() {
    const text = value.trim();
    if (!text) return;
    dispatch("submit", text);
    value = "";
  }

  function onKeydown(e: KeyboardEvent) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      onSubmit();
    }
  }
</script>

<div class="flex items-center gap-2 px-4 py-3">
  <input
    bind:this={inputEl}
    bind:value
    type="text"
    class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-base ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
    placeholder="What's on your mind?"
    on:keydown={onKeydown}
  />
  <button
    class="inline-flex items-center justify-center rounded-full w-10 h-10 bg-primary text-primary-foreground hover:bg-primary/90 border-none text-lg cursor-pointer shrink-0"
    on:click={onSubmit}
    aria-label="Submit"
  >→</button>
</div>
