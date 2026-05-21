<script lang="ts">
  import { onMount } from "svelte";
  import { loadDates, typeFilter } from "../stores/capsuleStore";
  import SearchBar from "../components/SearchBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import CapsuleList from "../components/CapsuleList.svelte";
  import QuickCaptureSheet from "../components/QuickCaptureSheet.svelte";
  import PullToRefresh from "../components/PullToRefresh.svelte";
  import { Native } from "../bridge/native";

  let showQuickCapture = false;
  let syncError = "";

  onMount(() => {
    loadDates();
    const unsub = Native.on("dataChanged", () => loadDates());
    // Auto-sync on home open if setting enabled
    Native.getSettings().then(s => {
      if (s.enableFnsSync && s.fnsAutoSyncOnHomeOpen) {
        Native.triggerSync().catch(() => {});
      }
    });
    return unsub;
  });

  function openCapture() {
    showQuickCapture = true;
  }

  function handleQuickCaptureSubmit() {
    showQuickCapture = false;
    loadDates();
  }

  function handleQuickCaptureCancel() {
    showQuickCapture = false;
  }

  function handleTypeChange(e: CustomEvent<string>) {
    typeFilter.set(e.detail);
  }

  async function handleRefresh() {
    const result = await Native.triggerSync();
    if (result.skipped) return;
    if (result.success === false && result.error) {
      syncError = "同步失败：" + result.error;
      setTimeout(() => (syncError = ""), 4000);
    }
  }
</script>

<div class="home">
  <header class="top-bar" data-testid="home-header">
    <h1 class="title">MindDump</h1>
    <div class="top-actions">
      <button class="top-btn" on:click={() => location.hash = '#/trash'}>回收站</button>
      <button class="top-btn" on:click={() => location.hash = '#/settings'}>设置</button>
    </div>
  </header>
  <SearchBar />
  <CapsuleTypePicker selected={$typeFilter} on:change={handleTypeChange} />
  <main class="list-container">
    <PullToRefresh onRefresh={handleRefresh}>
      <CapsuleList />
    </PullToRefresh>
  </main>
  <button class="fab" data-testid="quick-capture-btn" on:click={openCapture} aria-label="New capsule">+</button>

  {#if syncError}
    <div class="toast-error" data-testid="sync-error-toast">{syncError}</div>
  {/if}

  <QuickCaptureSheet
    isOpen={showQuickCapture}
    on:submit={handleQuickCaptureSubmit}
    on:cancel={handleQuickCaptureCancel}
  />
</div>

<style>
  .home {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
  }
  .top-bar {
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
    padding: 16px;
    padding-top: max(16px, env(safe-area-inset-top));
    display: flex;
    align-items: center;
    justify-content: space-between;
  }
  .top-actions {
    display: flex;
    gap: 8px;
  }
  .top-btn {
    background: transparent;
    border: 1px solid var(--md-top-bar-fg);
    color: var(--md-top-bar-fg);
    padding: 4px 12px;
    border-radius: 6px;
    font-size: 13px;
    cursor: pointer;
    opacity: 0.85;
    white-space: nowrap;
  }
  .top-btn:active { opacity: 0.6; }
  .title { font-size: 20px; font-weight: 700; }
  .list-container {
    flex: 1;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
  }
  .fab {
    position: fixed;
    bottom: max(24px, env(safe-area-inset-bottom));
    right: 24px;
    width: 56px;
    height: 56px;
    border-radius: 50%;
    background: var(--md-accent);
    color: var(--md-top-bar-fg);
    border: none;
    font-size: 28px;
    cursor: pointer;
    box-shadow: 0 4px 12px rgba(0,0,0,0.3);
    display: flex;
    align-items: center;
    justify-content: center;
    z-index: 10;
  }
  .fab:active { transform: scale(0.95); }
  .toast-error {
    position: fixed;
    top: max(8px, env(safe-area-inset-top));
    left: 50%;
    transform: translateX(-50%);
    background: #e74c3c;
    color: #fff;
    padding: 10px 20px;
    border-radius: 8px;
    font-size: 14px;
    z-index: 100;
    box-shadow: 0 4px 12px rgba(0,0,0,0.3);
    animation: fadeIn 0.2s ease-out;
  }
  @keyframes fadeIn {
    from { opacity: 0; transform: translateX(-50%) translateY(-10px); }
    to { opacity: 1; transform: translateX(-50%) translateY(0); }
  }
</style>
