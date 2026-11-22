<script lang="ts">
  import type {
    PermissionId,
    PermissionSnapshotJson,
    PermissionStatusJson,
  } from "../bridge/native";
  import PermissionCard from "./PermissionCard.svelte";
  import { PERMISSION_ORDER, summarizePermissions } from "../lib/permissionCopy";

  export let snapshot: PermissionSnapshotJson | null = null;
  export let loading = false;
  export let error: string | null = null;
  export let busyId: PermissionId | null = null;
  export let onAction: (id: PermissionId) => void;
  export let onRefresh: () => void;

  $: summary = snapshot ? summarizePermissions(snapshot.items) : null;
  $: orderedItems = snapshot
    ? PERMISSION_ORDER
        .map((id) => snapshot!.items.find((item) => item.id === id))
        .filter((item): item is PermissionStatusJson => item !== undefined)
    : [];
</script>

<section class="group" data-testid="permission-group">
  <h2 class="group-title">权限</h2>

  {#if loading && !snapshot}
    <p class="hint">正在检查权限…</p>
  {:else if snapshot}
    {#if summary?.text}
      <div class="perm-summary" class:danger={summary?.tone === "danger"} role="status">
        <span class="perm-summary-text">{summary.text}</span>
        {#if summary.hint}
          <span class="perm-summary-hint">{summary.hint}</span>
        {/if}
      </div>
    {/if}

    {#each orderedItems as item (item.id)}
      <PermissionCard
        {item}
        busy={busyId === item.id}
        {onAction}
      />
    {/each}

    {#if error}
      <p class="perm-error" role="alert">权限操作失败：{error}</p>
    {/if}

    <button
      class="perm-refresh"
      type="button"
      disabled={loading}
      on:click={onRefresh}
    >
      {loading ? "检查中…" : "重新检查"}
    </button>
  {/if}
</section>

<style>
  .perm-summary {
    margin: 2px 0 8px;
    padding: 8px 10px;
    border-radius: 10px;
    background: color-mix(in srgb, var(--md-orange) 12%, transparent);
    color: var(--md-orange);
    font-size: 12.5px;
    line-height: 1.45;
    display: flex;
    flex-direction: column;
    gap: 2px;
  }
  /* 无障碍失效升格为红色摘要（与 Home 健康横幅一致）。 */
  .perm-summary.danger {
    background: color-mix(in srgb, var(--md-red) 14%, transparent);
    color: var(--md-red);
  }
  .perm-summary-hint {
    font-size: 11.5px;
    opacity: 0.85;
  }
  .perm-error {
    margin: 8px 0 0;
    color: var(--md-red);
    font-size: 12.5px;
    line-height: 1.45;
  }
  .perm-refresh {
    margin-top: 10px;
    min-height: 44px;
    padding: 0 16px;
    border: 1px solid var(--md-divider-strong);
    border-radius: 999px;
    background: none;
    color: var(--md-fg2);
    font-size: 12px;
    cursor: pointer;
  }
  .perm-refresh:disabled {
    opacity: 0.55;
    cursor: default;
  }
  .perm-refresh:active:not(:disabled) {
    background: var(--md-divider);
  }
  .hint {
    font-size: 12px;
    color: var(--md-secondary);
    margin: 4px 0 8px;
  }
</style>
