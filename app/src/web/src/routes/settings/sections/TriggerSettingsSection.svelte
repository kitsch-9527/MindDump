<script lang="ts">
  import "../settings-shared.css";
  import { patchSetting, savingKey, settings } from "../../../stores/settingsStore";

  /** T_latch 以秒为单位展示/拖动（存储仍为毫秒，UI 层换算，无需数据迁移）。 */
  function formatSeconds(ms: number): string {
    const s = ms / 1000;
    return Number.isInteger(s) ? String(s) : s.toFixed(2).replace(/0+$/, "").replace(/\.$/, "");
  }
</script>

{#if $settings}
  <div class="set-groups">
    <section class="set-group">
      <h2 class="set-group-title">音量键</h2>

      <label class="set-row">
        <span>音量键触发</span>
        <input
          type="checkbox"
          checked={$settings.isVolumeTriggerEnabled}
          disabled={$savingKey === "isVolumeTriggerEnabled"}
          on:change={(e) => patchSetting("isVolumeTriggerEnabled", e.currentTarget.checked)}
        />
      </label>

      <label class="set-row">
        <span>触发键位</span>
        <select
          value={$settings.volumeTriggerKey}
          on:change={(e) => patchSetting("volumeTriggerKey", e.currentTarget.value)}
        >
          <option value="volume_down">音量下键</option>
          <option value="volume_up">音量上键</option>
        </select>
      </label>
    </section>

    <section class="set-group">
      <h2 class="set-group-title">阈值</h2>

      <div class="set-row">
        <span>长按阈值（T_trigger）</span>
        <span class="set-row-value">{$settings.longPressThresholdMs}ms</span>
      </div>
      <input
        type="range"
        min={$settings.thresholds.tTriggerMinMs}
        max={$settings.thresholds.tTriggerMaxMs}
        step="10"
        value={$settings.longPressThresholdMs}
        on:change={(e) => patchSetting("longPressThresholdMs", Number(e.currentTarget.value))}
      />
      <p class="set-hint">跨过阈值 = 开始录音（双短震）</p>

      <div class="set-row">
        <span>键盘模式阈值（T_kb）</span>
        <span class="set-row-value">{$settings.volumeKeyKeyboardThresholdMs}ms</span>
      </div>
      <input
        type="range"
        min={$settings.thresholds.tKbMinMs}
        max={$settings.thresholds.tKbMaxMs}
        step="10"
        value={$settings.volumeKeyKeyboardThresholdMs}
        on:change={(e) => patchSetting("volumeKeyKeyboardThresholdMs", Number(e.currentTarget.value))}
      />
      <p class="set-hint">跨过（微震）后松手 = 键盘输入；此前松手 = 音量原义</p>

      <div class="set-row">
        <span>锁定持续录音（T_latch，0=关）</span>
        <span class="set-row-value">{formatSeconds($settings.volumeHoldAutorecordArmMs)}s</span>
      </div>
      <input
        type="range"
        min={0}
        max={$settings.thresholds.tLatchMaxMs / 1000}
        step="0.1"
        value={$settings.volumeHoldAutorecordArmMs / 1000}
        on:change={(e) => patchSetting("volumeHoldAutorecordArmMs", Math.round(Number(e.currentTarget.value) * 1000))}
      />
      <p class="set-hint">持续按住此时长后自动锁定持续录音；0 = 关</p>
    </section>

    <p class="set-hint">阈值经 TriggerSettingsStore 双侧 coerce 后热广播至 VolumeKeyAccessibilityService，无需重启。</p>
  </div>
{/if}
