<script lang="ts">
  import { onMount } from "svelte";
  import "../settings-shared.css";
  import type { PermissionId } from "../../../bridge/native";
  import PermissionGroup from "../../../components/PermissionGroup.svelte";
  import {
    openPermissionSettings,
    permissionError,
    permissionLoading,
    permissionSnapshot,
    refreshPermissions,
    requestPermission,
  } from "../../../stores/permissionStore";

  // 权限中心（08 号 §4 / 06 号计划）：PermissionGroup 整体平移，本组件仅包装。
  let permissionBusyId: PermissionId | null = null;

  onMount(() => {
    void refreshPermissions();
  });

  async function handlePermissionAction(id: PermissionId) {
    if (permissionBusyId) return;
    const item = $permissionSnapshot?.items.find((entry) => entry.id === id);
    if (!item) return;
    permissionBusyId = id;
    try {
      if (item.action === "request") {
        await requestPermission(id);
      } else if (item.action === "open_settings") {
        await openPermissionSettings(id);
      } else {
        await refreshPermissions([id]);
      }
    } finally {
      permissionBusyId = null;
    }
  }
</script>

<div class="set-groups">
  <PermissionGroup
    snapshot={$permissionSnapshot}
    loading={$permissionLoading}
    error={$permissionError}
    busyId={permissionBusyId}
    onAction={(id) => void handlePermissionAction(id)}
    onRefresh={() => void refreshPermissions()}
  />
</div>
