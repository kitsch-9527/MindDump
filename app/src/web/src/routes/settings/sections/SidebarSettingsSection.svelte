<script lang="ts">
  import "../settings-shared.css";
  import {
    patchSetting,
    resetSidebarLayout,
    savingKey,
    settings,
  } from "../../../stores/settingsStore";
</script>

{#if $settings}
  <div class="set-groups">
    <section class="set-group">
      <h2 class="set-group-title">边缘把手</h2>

      <label class="set-row">
        <span>边缘把手</span>
        <input
          type="checkbox"
          checked={$settings.showSmartSidebarHandle}
          disabled={$savingKey === "showSmartSidebarHandle"}
          on:change={(e) => patchSetting("showSmartSidebarHandle", e.currentTarget.checked)}
        />
      </label>

      <!-- 智能侧边栏布局（21 号 §3.4 v2）：侧边 + 把手垂直位；面板宽高自适应。 -->
      {#if $settings.showSmartSidebarHandle}
        <div class="set-row">
          <span>侧边栏侧</span>
          <span class="set-seg">
            <button class:seg-on={$settings.smartSidebarSide === "right"} aria-pressed={$settings.smartSidebarSide === "right"} on:click={() => patchSetting("smartSidebarSide", "right")}>右侧</button>
            <button class:seg-on={$settings.smartSidebarSide === "left"} aria-pressed={$settings.smartSidebarSide === "left"} on:click={() => patchSetting("smartSidebarSide", "left")}>左侧</button>
          </span>
        </div>
        <div class="set-row">
          <span>把手位置（垂直）</span>
          <span class="set-row-value">{Math.round($settings.smartSidebarHandleYPct * 100)}%</span>
        </div>
        <input
          type="range"
          min="8"
          max="92"
          step="1"
          value={Math.round($settings.smartSidebarHandleYPct * 100)}
          aria-label="把手位置"
          on:change={(e) => patchSetting("smartSidebarHandleYPct", Number(e.currentTarget.value) / 100)}
        />
        <div class="set-row">
          <span>把手显示</span>
          <span class="set-seg">
            <button class:seg-on={$settings.handleDisplayMode === "always"} aria-pressed={$settings.handleDisplayMode === "always"} on:click={() => patchSetting("handleDisplayMode", "always")}>常驻</button>
            <button class:seg-on={$settings.handleDisplayMode === "auto_hide"} aria-pressed={$settings.handleDisplayMode === "auto_hide"} on:click={() => patchSetting("handleDisplayMode", "auto_hide")}>自动隐藏</button>
          </span>
        </div>
        <div class="set-row">
          <span>把手大小</span>
          <span class="set-row-value">{Math.round($settings.handleSizeScale * 100)}%</span>
        </div>
        <input
          type="range"
          min="80"
          max="140"
          step="5"
          value={Math.round($settings.handleSizeScale * 100)}
          aria-label="把手大小"
          on:change={(e) => patchSetting("handleSizeScale", Number(e.currentTarget.value) / 100)}
        />
        <div class="set-row">
          <span>把手透明度</span>
          <span class="set-row-value">{Math.round($settings.handleOpacity * 100)}%</span>
        </div>
        <input
          type="range"
          min="0"
          max="100"
          step="5"
          value={Math.round($settings.handleOpacity * 100)}
          aria-label="把手透明度"
          on:change={(e) => patchSetting("handleOpacity", Number(e.currentTarget.value) / 100)}
        />
        <div class="set-row">
          <button class="set-sidebar-reset-btn" on:click={() => void resetSidebarLayout()}>重置把手布局</button>
        </div>
        <p class="set-hint">把手位置/大小/透明度均在本页设置；长按把手可重置位置。自动隐藏：8 秒无操作后淡出，触摸把手即恢复。把手依赖系统无障碍服务，状态见「权限中心」。</p>
      {/if}
    </section>
  </div>
{/if}
