<script lang="ts">
  import { permissionSnapshot } from "../stores/permissionStore";
  import { summarizePermissions } from "../lib/permissionCopy";
  import { navigate } from "../stores/routeStore";

  let dismissedText: string | null = null;
  $: summary = $permissionSnapshot ? summarizePermissions($permissionSnapshot.items) : null;
  $: visible = Boolean(summary?.text) && summary?.text !== dismissedText;

  function openSettings() {
    // 权限横幅直达权限中心子页（09 号《设置分类导航改造计划》§4 深链）
    navigate("#/settings/permissions");
  }
</script>

{#if visible && summary?.text}
  <div class="health-banner" class:danger={summary?.tone === "danger"} role="status" data-testid="permission-health-banner">
    <div class="health-body">
      <span class="health-text">{summary.text}</span>
      {#if summary.hint}
        <span class="health-hint">{summary.hint}</span>
      {/if}
    </div>
    <button class="health-action" type="button" on:click={openSettings}>去设置</button>
    <button
      class="health-close"
      type="button"
      aria-label="关闭权限提示"
      on:click={() => (dismissedText = summary?.text ?? null)}
    >×</button>
  </div>
{/if}

<style>
  .health-banner {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0 16px 8px;
    padding: 8px 10px;
    border-radius: 10px;
    background: color-mix(in srgb, var(--md-orange) 12%, transparent);
    color: var(--md-orange);
    font-size: 12.5px;
    line-height: 1.4;
  }
  /* 无障碍失效（核心触发通道）升格为红色横幅，覆盖被系统安全策略清洗的场景。 */
  .health-banner.danger {
    background: color-mix(in srgb, var(--md-red) 14%, transparent);
    color: var(--md-red);
  }
  .health-body {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 2px;
  }
  .health-text {
    min-width: 0;
    /* 限高（长语音布局修复）：高横幅会与语音条/操作行争高 —— 录入卡固定高度下
       长文案横幅曾把「停止语音/保存」顶出卡底。正文 2 行 + 提示 2 行封顶。 */
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
  .health-hint {
    font-size: 11.5px;
    opacity: 0.85;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
  .health-action {
    flex: none;
    min-height: 44px;
    padding: 0 12px;
    border: 1px solid currentColor;
    border-radius: 999px;
    background: none;
    color: inherit;
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
  }
  .health-close {
    flex: none;
    width: 44px;
    height: 44px;
    border: none;
    background: none;
    color: inherit;
    font-size: 20px;
    cursor: pointer;
  }
</style>
