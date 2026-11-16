<script lang="ts">
  import type { PermissionId, PermissionStatusJson } from "../bridge/native";
  import {
    permissionActionLabel,
    permissionDescription,
    permissionMissingHint,
    permissionStateLabel,
    permissionTitle,
    permissionTone,
  } from "../lib/permissionCopy";

  export let item: PermissionStatusJson;
  export let busy = false;
  export let onAction: (id: PermissionId) => void;

  $: tone = permissionTone(item.state);
  $: actionLabel = permissionActionLabel(item);
  $: showMissing = !item.granted && item.state !== "not_applicable";
</script>

<div class="perm-card" data-testid={`permission-${item.id}`}>
  <div class="perm-head">
    <span class="perm-title">{permissionTitle(item.id)}</span>
    <span class="perm-state {tone}">{permissionStateLabel(item.state)}</span>
  </div>
  <p class="perm-desc">{permissionDescription(item.id)}</p>
  {#if showMissing}
    <p class="perm-missing">{permissionMissingHint(item.id)}</p>
  {/if}
  {#if actionLabel}
    <button
      class="perm-action"
      type="button"
      disabled={busy}
      aria-label={`${permissionTitle(item.id)}：${actionLabel}`}
      on:click={() => onAction(item.id)}
    >
      {busy ? "处理中…" : actionLabel}
    </button>
  {/if}
</div>

<style>
  .perm-card {
    padding: 10px 0;
    border-bottom: 1px solid var(--md-divider);
  }
  .perm-card:last-child {
    border-bottom: none;
  }
  .perm-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
  }
  .perm-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--md-primary);
  }
  .perm-state {
    flex: none;
    font-size: 12px;
    font-weight: 600;
    padding: 3px 8px;
    border-radius: 999px;
    background: var(--md-divider);
    color: var(--md-secondary);
  }
  .perm-state.ok {
    color: var(--md-green);
    background: color-mix(in srgb, var(--md-green) 14%, transparent);
  }
  .perm-state.warn {
    color: var(--md-orange);
    background: color-mix(in srgb, var(--md-orange) 14%, transparent);
  }
  .perm-state.muted {
    color: var(--md-secondary);
    background: var(--md-divider);
  }
  .perm-desc {
    margin: 4px 0 0;
    font-size: 12.5px;
    line-height: 1.45;
    color: var(--md-secondary);
  }
  .perm-missing {
    margin: 3px 0 0;
    font-size: 12px;
    line-height: 1.45;
    color: var(--md-orange);
  }
  .perm-action {
    margin-top: 8px;
    min-height: 44px;
    padding: 0 16px;
    border: 1px solid var(--md-divider-strong);
    border-radius: 999px;
    background: var(--md-surface);
    color: var(--md-fg);
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
  }
  .perm-action:disabled {
    opacity: 0.55;
    cursor: default;
  }
  .perm-action:active:not(:disabled) {
    background: var(--md-divider);
  }
</style>
