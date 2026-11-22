<script lang="ts">
  import "../settings-shared.css";
  import { patchSetting, savingKey, settings } from "../../../stores/settingsStore";
</script>

{#if $settings}
  <div class="set-groups">
    <section class="set-group">
      <h2 class="set-group-title">存储</h2>

      <!-- 自旧「快捷触发」组移入（09 号计划 §3）：不参与触发链路，属存储维护。 -->
      <label class="set-row">
        <span>自动清理无引用图片</span>
        <input
          type="checkbox"
          checked={$settings.autoCleanupImages}
          disabled={$savingKey === "autoCleanupImages"}
          on:change={(e) => patchSetting("autoCleanupImages", e.currentTarget.checked)}
        />
      </label>
    </section>

    <section class="set-group">
      <h2 class="set-group-title">同步</h2>
      <div class="set-row nav-sync-disabled">
        <span>同步</span>
        <span class="set-row-value">—</span>
      </div>
      <p class="set-hint">同步功能已移除（09 号设计）；接口位保留，重新立项时回填。</p>
    </section>
  </div>
{/if}
