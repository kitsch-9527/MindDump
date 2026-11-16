<script lang="ts">
  import { setSearchQuery } from "../stores/capsuleStore";

  let value = "";
  // 250ms 防抖 + FTS 优先搜索（capsuleStore.setSearchQuery）
  $: setSearchQuery(value);
</script>

<!-- S3（D-10）：leading search 图标 + aria-label + rPaperCard（SB-3/SB-4 修复） -->
<div class="search-bar">
  <svg class="search-ic" viewBox="0 0 24 24" aria-hidden="true">
    <path d="M15.5 14h-.79l-.28-.27a6.5 6.5 0 1 0-.7.7l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0A4.5 4.5 0 1 1 14 9.5 4.5 4.5 0 0 1 9.5 14z"/>
  </svg>
  <input
    type="search"
    bind:value
    placeholder="搜索胶囊…"
    class="search-input"
    aria-label="搜索胶囊"
  />
</div>

<style>
  .search-bar {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0 16px 8px;
    padding: 0 14px;
    min-height: 44px;
    border: 1px solid var(--md-divider);
    border-radius: var(--md-r-paper-card);
    background: var(--md-surface);
  }
  .search-ic { width: 16px; height: 16px; fill: var(--md-fg3); flex: none; }
  .search-input {
    flex: 1;
    min-height: 42px;
    border: none;
    background: none;
    outline: none;
    font-size: 14px;
    color: var(--md-fg);
  }
  .search-bar:focus-within { border-color: var(--md-accent); }
  .search-input::placeholder { color: var(--md-fg3); }
</style>
