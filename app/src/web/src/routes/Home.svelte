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
  import SystemHealthBanner from "../components/SystemHealthBanner.svelte";
  import { navigate, routeState } from "../stores/routeStore";
  import { CAPSULE_TYPES } from "../lib/typeLabels";

  let listContainer: HTMLElement;
  let groups: DateGroup[] = [];

  // 原生侧边栏「全部」入口：待办 → #/home?type=ORANGE，最近 → #/home?type=ALL。
  // 只依赖 $routeState（不读 $typeFilter），避免用户手选筛选后被回路重置。
  $: {
    const type = $routeState.params.get("type");
    if (type && CAPSULE_TYPES.some((t) => t.value === type)) {
      typeFilter.set(type);
    }
  }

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

<!-- S3（H-1~H-11 修复）：中性顶栏（去棕底）、SVG 图标（禁 emoji）、44dp 命中、
     FAB accent 蓝蓝 pill、640dp 限宽（16 §3.1 P2/P3）、stagger 入场。 -->
<div class="home">
  <header class="top-bar">
    <h1 class="title" data-testid="home-header">MindDump</h1>
    <div class="top-actions">
      <button class="icon-btn" on:click={openTrash} aria-label="回收站" data-testid="nav-trash">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>
      </button>
      <button class="icon-btn" on:click={openSettings} aria-label="设置" data-testid="nav-settings">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/></svg>
      </button>
    </div>
  </header>
  <div class="home-width">
    <SystemHealthBanner />
    <SearchBar />
    <CapsuleTypePicker selected={$typeFilter} on:change={handleTypeChange} />
    <main class="list-container" bind:this={listContainer}>
      <CapsuleList bind:groups />
    </main>
  </div>
  <button class="fab" on:click={openCapture} aria-label="新建胶囊" data-testid="quick-capture-btn">
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/></svg>
  </button>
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
  /* 折叠屏限宽（16 §3.1）：内容列居中，窄屏自然满宽 */
  .home-width {
    flex: 1;
    display: flex;
    flex-direction: column;
    width: 100%;
    max-width: 640px;
    margin: 0 auto;
    min-height: 0;
  }
  .top-bar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    background: var(--md-canvas);
    color: var(--md-fg);
    padding: 16px 16px 8px;
    padding-top: max(16px, env(safe-area-inset-top));
  }
  .title { font: var(--md-t-titleL); font-size: 20px; }
  .top-actions { display: flex; gap: 4px; }
  .icon-btn {
    width: 44px;
    height: 44px;
    background: none;
    border: none;
    color: var(--md-fg2);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    border-radius: 12px;
  }
  .icon-btn svg { width: 22px; height: 22px; fill: currentColor; }
  .icon-btn:active { background: var(--md-divider); }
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
    color: #fff;
    border: none;
    cursor: pointer;
    box-shadow: 0 6px 18px rgba(10, 132, 255, 0.4);
    display: flex;
    align-items: center;
    justify-content: center;
    z-index: 10;
    transition: transform var(--md-duration-fast) var(--md-ease-standard);
  }
  .fab svg { width: 26px; height: 26px; fill: currentColor; }
  .fab:active { transform: scale(0.94); }
</style>
