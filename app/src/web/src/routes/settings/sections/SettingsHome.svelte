<script lang="ts">
  import { navigate } from "../../../stores/routeStore";
  import {
    debuggable,
    settings,
    voiceModelInstalled,
  } from "../../../stores/settingsStore";
  import { permissionSnapshot } from "../../../stores/permissionStore";
  import {
    appearanceSummary,
    generalSummary,
    permissionSummary,
    sidebarSummary,
    triggerSummary,
    voiceSummary,
  } from "../../../lib/settingsSummary";

  // 分类导航首页（09 号计划 §3）：纯导航层，行摘要由 settings / 权限快照派生。
  $: perm = permissionSummary($permissionSnapshot);
  $: triggerSum = $settings ? triggerSummary($settings) : "";
  $: sidebarSum = $settings ? sidebarSummary($settings) : "";
  $: appearanceSum = $settings ? appearanceSummary($settings) : "";
  $: generalSum = $settings ? generalSummary($settings) : "";
</script>

<div class="nav-groups">
  {#if perm.attention}
    <button class="nav-banner" data-testid="settings-nav-permissions-banner" on:click={() => navigate("#/settings/permissions")}>
      <span class="dot-warn" aria-hidden="true"></span>
      <span>
        <span class="t">权限需注意</span>
        <span class="d">{perm.text}</span>
      </span>
      <span class="arrow" aria-hidden="true">›</span>
    </button>
  {/if}

  <div class="nav-group-label">功能</div>
  <div class="navlist">
    <button class="nav-row" class:off={triggerSum === "已关闭"} data-testid="settings-nav-trigger" on:click={() => navigate("#/settings/trigger")}>
      <span class="nav-ic tint-blue" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 8h16M4 16h16"/><circle cx="9" cy="8" r="2.6" fill="currentColor" stroke="none"/><circle cx="15" cy="16" r="2.6" fill="currentColor" stroke="none"/></svg>
      </span>
      <span class="txt"><span class="name">快捷触发</span><span class="sum">{triggerSum}</span></span>
      <span class="chev" aria-hidden="true">›</span>
    </button>
    <button class="nav-row" class:off={sidebarSum === "已关闭"} data-testid="settings-nav-sidebar" on:click={() => navigate("#/settings/sidebar")}>
      <span class="nav-ic tint-green" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="4" width="18" height="16" rx="4"/><rect x="16.5" y="9" width="3.5" height="6" rx="1.75" fill="currentColor" stroke="none"/></svg>
      </span>
      <span class="txt"><span class="name">智能侧边栏</span><span class="sum">{sidebarSum}</span></span>
      <span class="chev" aria-hidden="true">›</span>
    </button>
    <button class="nav-row" data-testid="settings-nav-voice" on:click={() => navigate("#/settings/voice")}>
      <span class="nav-ic tint-orange" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="9.5" y="3" width="5" height="10" rx="2.5"/><path d="M6 11a6 6 0 0 0 12 0M12 17v4"/></svg>
      </span>
      <span class="txt"><span class="name">语音识别</span><span class="sum">{voiceSummary($voiceModelInstalled)}</span></span>
      <span class="chev" aria-hidden="true">›</span>
    </button>
    <button class="nav-row" data-testid="settings-nav-appearance" on:click={() => navigate("#/settings/appearance")}>
      <span class="nav-ic tint-blue" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="8"/><path d="M12 4a8 8 0 0 1 0 16z" fill="currentColor" stroke="none"/></svg>
      </span>
      <span class="txt"><span class="name">外观</span><span class="sum">{appearanceSum}</span></span>
      <span class="chev" aria-hidden="true">›</span>
    </button>
  </div>

  <div class="nav-group-label">系统</div>
  <div class="navlist">
    <button class="nav-row" data-testid="settings-nav-permissions" on:click={() => navigate("#/settings/permissions")}>
      <span class="nav-ic tint-red" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"><path d="M12 3l7 3v6c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z"/></svg>
      </span>
      <span class="txt"><span class="name">权限中心</span><span class="sum">{perm.text}</span></span>
      {#if perm.attention}<span class="badge" aria-label="有权限需注意"></span>{/if}
      <span class="chev" aria-hidden="true">›</span>
    </button>
    <button class="nav-row" data-testid="settings-nav-general" on:click={() => navigate("#/settings/general")}>
      <span class="nav-ic tint-gray" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"><path d="M3 7l9-4 9 4v10l-9 4-9-4z"/><path d="M3 7l9 4 9-4M12 11v10"/></svg>
      </span>
      <span class="txt"><span class="name">存储与通用</span><span class="sum">{generalSum}</span></span>
      <span class="chev" aria-hidden="true">›</span>
    </button>
  </div>

  {#if $debuggable}
    <div class="nav-group-label">开发者</div>
    <div class="navlist">
      <button class="nav-row" data-testid="settings-nav-debug" on:click={() => navigate("#/settings/debug")}>
        <span class="nav-ic tint-gray dim" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M14.7 6.3a4 4 0 0 0-5.4 5.4L4 17v3h3l5.3-5.3a4 4 0 0 0 5.4-5.4l-2.4 2.4-2.6-2.6z"/></svg>
        </span>
        <span class="txt"><span class="name">调试</span><span class="sum">仅 Debug 构建显示</span></span>
        <span class="chev" aria-hidden="true">›</span>
      </button>
    </div>
  {/if}
</div>
