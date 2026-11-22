<script lang="ts">
  import { onMount } from "svelte";
  import "./settings/settings-shared.css";
  import { navigate, routeState } from "../stores/routeStore";
  import {
    dismissFeaturePrompt,
    featurePrompt,
    loadAppInfo,
    loadSettings,
    openFeaturePrompt,
    refreshVoiceModel,
    settings,
    settingsLoadError,
  } from "../stores/settingsStore";
  import PermissionPrompt from "../components/PermissionPrompt.svelte";
  import SettingsHome from "./settings/sections/SettingsHome.svelte";
  import TriggerSettingsSection from "./settings/sections/TriggerSettingsSection.svelte";
  import SidebarSettingsSection from "./settings/sections/SidebarSettingsSection.svelte";
  import VoiceSettingsSection from "./settings/sections/VoiceSettingsSection.svelte";
  import AppearanceSettingsSection from "./settings/sections/AppearanceSettingsSection.svelte";
  import PermissionsSettingsSection from "./settings/sections/PermissionsSettingsSection.svelte";
  import GeneralSettingsSection from "./settings/sections/GeneralSettingsSection.svelte";
  import DebugSettingsSection from "./settings/sections/DebugSettingsSection.svelte";

  /**
   * 设置壳路由（09 号《设置分类导航改造计划》§4/§5）：
   * `#/settings` 分类导航首页；`#/settings/{trigger|sidebar|voice|appearance|
   * permissions|general|debug}` 独立子页。保活容器不变——子路由在本组件内分发
   * （routeStore 已全局监听 hashchange）；未知子路由兜底回首页。
   */

  const SECTIONS: Record<string, typeof SettingsHome> = {
    trigger: TriggerSettingsSection,
    sidebar: SidebarSettingsSection,
    voice: VoiceSettingsSection,
    appearance: AppearanceSettingsSection,
    permissions: PermissionsSettingsSection,
    general: GeneralSettingsSection,
    debug: DebugSettingsSection,
  };

  const TITLES: Record<string, string> = {
    trigger: "快捷触发",
    sidebar: "智能侧边栏",
    voice: "语音识别",
    appearance: "外观",
    permissions: "权限中心",
    general: "存储与通用",
    debug: "调试",
  };

  $: subId = parseSubId($routeState.route);

  function parseSubId(route: string): string | null {
    const m = route.match(/^\/settings\/([a-z]+)$/);
    return m && m[1] in SECTIONS ? m[1] : null;
  }

  function goBack() {
    if (subId) navigate("#/settings");
    else navigate("#/home");
  }

  let scroller: HTMLElement;
  // 子页切换回到顶部（保活容器内 .settings 自身滚动）
  $: if (scroller && subId !== undefined) scroller.scrollTop = 0;

  onMount(() => {
    void loadSettings();
    void loadAppInfo();
    // 模型状态供首页「语音识别」行摘要与语音子页共用（拆分回归修复：原单页 onMount 拉取）
    void refreshVoiceModel();
  });
</script>

<div class="settings" bind:this={scroller} data-testid={subId ? `settings-sub-${subId}` : "settings-page"}>
  <header class="top-bar">
    {#if subId}
      <button class="back-btn" data-testid="settings-back" on:click={goBack} aria-label="返回">←</button>
    {/if}
    <h1 class="title">{subId ? TITLES[subId] : "设置"}</h1>
  </header>

  {#if $settingsLoadError}
    <div class="error" role="alert">设置加载失败：{$settingsLoadError}</div>
  {:else if !$settings}
    <div class="loading">加载中…</div>
  {:else if subId}
    <svelte:component this={SECTIONS[subId]} />
  {:else}
    <SettingsHome />
  {/if}

  <PermissionPrompt
    open={$featurePrompt !== null}
    title={$featurePrompt?.title ?? ""}
    message={$featurePrompt?.message ?? ""}
    actionLabel="去开启"
    onAction={() => void openFeaturePrompt()}
    onDismiss={dismissFeaturePrompt}
  />
</div>

<style>
  .settings {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
    overflow-y: auto;
  }
  .top-bar {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 16px;
    padding-top: max(16px, env(safe-area-inset-top));
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
    position: sticky;
    top: 0;
    z-index: 10;
  }
  .back-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 20px;
    cursor: pointer;
    min-height: var(--md-touch-min);
    min-width: var(--md-touch-min);
  }
  .title { font-size: 18px; font-weight: 600; }
  .loading { padding: 24px; text-align: center; color: var(--md-secondary); }
  .error { padding: 16px; color: #b3261e; font-size: 14px; }
</style>
