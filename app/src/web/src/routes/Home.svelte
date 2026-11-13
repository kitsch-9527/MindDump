<script lang="ts">
  import { onMount } from "svelte";
  import {
    loadDates,
    loadCapsulesForDate,
    FIRST_SCREEN_GROUPS,
    typeFilter,
    type DateGroup,
  } from "../stores/capsuleStore";
  import SearchBar from "../components/SearchBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import CapsuleList from "../components/CapsuleList.svelte";
  import { navigate } from "../stores/routeStore";

  let listContainer: HTMLElement;
  let groups: DateGroup[] = [];

  // β2：首屏 3 组 + 视口内懒加载（IntersectionObserver）
  let observer: IntersectionObserver | null = null;

  function observeSentinels(root: HTMLElement) {
    observer?.disconnect();
    observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (!entry.isIntersecting) continue;
          const date = (entry.target as HTMLElement).dataset.date;
          if (date) void loadCapsulesForDate(date);
        }
      },
      { root, rootMargin: "240px 0px" },
    );
    root.querySelectorAll<HTMLElement>("[data-date-sentinel]").forEach((el) => {
      observer!.observe(el);
    });
  }

  $: if (listContainer && groups) {
    // groups 变化后重挂 sentinel（下一帧，等待 DOM 更新）
    requestAnimationFrame(() => observeSentinels(listContainer));
  }

  onMount(() => {
    void loadDates().then(() => {
      // 首屏 3 组立即拉取（不等待视口）
      const $groups = groups.slice(0, FIRST_SCREEN_GROUPS);
      for (const g of $groups) void loadCapsulesForDate(g.date);
    });
    return () => observer?.disconnect();
  });

  function openCapture() {
    navigate("#/capture?source=home");
  }

  function openSettings() {
    navigate("#/settings");
  }

  function openTrash() {
    navigate("#/trash");
  }

  function handleTypeChange(e: CustomEvent<string>) {
    typeFilter.set(e.detail);
  }
</script>

<div class="home">
  <header class="top-bar">
    <h1 class="title" data-testid="home-header">MindDump</h1>
    <div class="top-actions">
      <button class="icon-btn" on:click={openTrash} aria-label="Trash" data-testid="nav-trash">🗑</button>
      <button class="icon-btn" on:click={openSettings} aria-label="Settings" data-testid="nav-settings">⚙</button>
    </div>
  </header>
  <SearchBar />
  <CapsuleTypePicker selected={$typeFilter} on:change={handleTypeChange} />
  <main class="list-container" bind:this={listContainer}>
    <CapsuleList bind:groups />
  </main>
  <button class="fab" on:click={openCapture} aria-label="New capsule" data-testid="quick-capture-btn">+</button>
</div>

<style>
  .home {
    display: flex;
    flex-direction: column;
    height: 100%;
    min-height: 100%;
    min-height: 100dvh;
    background: var(--md-canvas);
  }
  .top-bar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
    padding: 16px;
    padding-top: max(16px, env(safe-area-inset-top));
  }
  .title { font-size: 20px; font-weight: 700; }
  .top-actions { display: flex; gap: 8px; }
  .icon-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 18px;
    cursor: pointer;
    padding: 4px 8px;
    border-radius: 6px;
  }
  .icon-btn:active { background: rgba(255, 255, 255, 0.12); }
  .list-container {
    flex: 1;
    min-height: 0;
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
</style>
