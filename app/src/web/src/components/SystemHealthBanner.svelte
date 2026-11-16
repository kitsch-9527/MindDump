<script lang="ts">
  import { permissionSnapshot } from "../stores/permissionStore";
  import { summarizePermissions } from "../lib/permissionCopy";
  import { navigate } from "../stores/routeStore";

  let dismissedText: string | null = null;
  $: summary = $permissionSnapshot ? summarizePermissions($permissionSnapshot.items) : null;
  $: visible = Boolean(summary?.text) && summary?.text !== dismissedText;

  function openSettings() {
    navigate("#/settings");
  }
</script>

{#if visible && summary?.text}
  <div class="health-banner" role="status" data-testid="permission-health-banner">
    <span class="health-text">{summary.text}</span>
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
  .health-text {
    flex: 1;
    min-width: 0;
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
