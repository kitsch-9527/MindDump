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

<div class="quick-input">
  <input
    bind:this={inputEl}
    bind:value
    type="text"
    class="input"
    placeholder="What's on your mind?"
    on:keydown={onKeydown}
  />
  <button class="submit-btn" on:click={onSubmit} aria-label="Submit">→</button>
</div>

<style>
  .quick-input {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 12px 16px;
    background: var(--md-paper);
    border: 1px solid var(--md-divider);
    border-radius: 16px;
    margin: 12px 16px;
  }
  .input {
    flex: 1;
    border: none;
    background: none;
    font-size: 16px;
    color: var(--md-primary);
    outline: none;
  }
  .input::placeholder { color: var(--md-notepad-hint); }
  .submit-btn {
    background: var(--md-accent);
    color: var(--md-top-bar-fg);
    border: none;
    width: 36px;
    height: 36px;
    border-radius: 50%;
    font-size: 18px;
    cursor: pointer;
  }
</style>
