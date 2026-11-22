<script lang="ts">
  import "../settings-shared.css";
  import { CAPSULE_TYPES } from "../../../lib/typeLabels";
  import { patchSetting, settings } from "../../../stores/settingsStore";

  // glassAlpha 热预览：拖动即写 CSS 变量（change 时才落库经桥）
  function applyGlassAlpha(v: number) {
    document.documentElement.style.setProperty("--md-glass-alpha", String(v));
  }
</script>

{#if $settings}
  <div class="set-groups">
    <section class="set-group">
      <h2 class="set-group-title">玻璃</h2>

      <div class="set-row">
        <span>玻璃透明度（全局实时）</span>
        <span class="set-row-value">{Math.round($settings.glassAlpha * 100)}%</span>
      </div>
      <input
        type="range"
        min={$settings.glassAlphaMin}
        max={$settings.glassAlphaMax}
        step="0.01"
        value={$settings.glassAlpha}
        aria-label="玻璃透明度"
        on:input={(e) => applyGlassAlpha(Number(e.currentTarget.value))}
        on:change={(e) => patchSetting("glassAlpha", Number(e.currentTarget.value))}
      />
      <div class="set-glass-preview">玻璃面预览 · 文字恒 100%</div>
    </section>

    <section class="set-group">
      <h2 class="set-group-title">主题</h2>
      <div class="set-row">
        <span class="set-seg">
          <button class:seg-on={$settings.theme === "auto"} aria-pressed={$settings.theme === "auto"} on:click={() => patchSetting("theme", "auto")}>跟随系统</button>
          <button class:seg-on={$settings.theme === "light"} aria-pressed={$settings.theme === "light"} on:click={() => patchSetting("theme", "light")}>浅色</button>
          <button class:seg-on={$settings.theme === "dark"} aria-pressed={$settings.theme === "dark"} on:click={() => patchSetting("theme", "dark")}>深色</button>
        </span>
      </div>
    </section>

    <section class="set-group">
      <h2 class="set-group-title">默认胶囊类型</h2>
      <div class="set-type-row" role="group" aria-label="默认胶囊类型">
        {#each CAPSULE_TYPES.filter((t) => t.value !== "ALL") as t (t.value)}
          <button
            class="set-type-chip"
            class:chip-on={$settings.defaultCapsuleType === t.value}
            style={`--c:${t.colorVar}`}
            aria-pressed={$settings.defaultCapsuleType === t.value}
            on:click={() => patchSetting("defaultCapsuleType", t.value)}
          >
            <span class="dot" aria-hidden="true"></span>{t.label}
          </button>
        {/each}
      </div>
    </section>
  </div>
{/if}
