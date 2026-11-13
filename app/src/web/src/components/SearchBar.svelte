<script lang="ts">
  import { setSearchQuery } from "../stores/capsuleStore";

  let value = "";
  // 250ms 防抖 + FTS 优先搜索（capsuleStore.setSearchQuery）
  $: setSearchQuery(value);
</script>

<div class="search-bar">
  <input
    type="search"
    bind:value
    placeholder="Search capsules..."
    class="search-input"
  />
</div>

<style>
  .search-bar { padding: 8px 16px; background: var(--md-canvas); }
  .search-input {
    width: 100%;
    padding: 10px 16px;
    border: 1px solid var(--md-divider);
    border-radius: 12px;
    font-size: 14px;
    background: var(--md-paper);
    color: var(--md-primary);
    outline: none;
  }
  .search-input:focus { border-color: var(--md-accent); }
  .search-input::placeholder { color: var(--md-notepad-hint); }
</style>
