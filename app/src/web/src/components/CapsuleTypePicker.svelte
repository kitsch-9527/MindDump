<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import { CAPSULE_TYPES } from "../lib/typeLabels";

  export let compact: boolean = false;
  export let selected: string = "ALL";
  /** 编辑/录入场景传 false：ALL 只是列表筛选值，不能作为胶囊类型保存。 */
  export let includeAll: boolean = true;

  const dispatch = createEventDispatcher<{ change: string }>();

  function select(t: string) {
    dispatch("change", t);
  }
</script>

<!-- S3（D-11/15 §4.4）：FilterChip = 中文语义名 + 7dp 色点 + 选中 accent 描边；
     色名英文不上 UI；aria-pressed 选中态语义（CP-7 修复）。 -->
<div class="type-picker" class:compact role="group" aria-label="胶囊类型">
  {#each CAPSULE_TYPES.filter((t) => includeAll || t.value !== "ALL") as t (t.value)}
    <button
      class="type-chip"
      class:active={selected === t.value}
      style={`--c:${t.colorVar}`}
      aria-pressed={selected === t.value}
      on:click={() => select(t.value)}
    >
      <span class="dot" aria-hidden="true"></span>{t.label}
    </button>
  {/each}
</div>

<style>
  .type-picker {
    display: flex;
    gap: 8px;
    padding: 8px 16px;
    overflow-x: auto;
    scrollbar-width: none;
    background: var(--md-canvas);
  }
  .type-picker::-webkit-scrollbar { display: none; }
  .type-picker.compact { padding: 4px 8px; }
  .type-chip {
    display: inline-flex;
    align-items: center;
    gap: 7px;
    min-height: 44px;
    padding: 0 14px;
    border-radius: var(--md-r-pill);
    border: 1px solid var(--md-divider-strong);
    background: var(--md-surface);
    color: var(--md-fg);
    font-size: 13px;
    font-weight: 500;
    cursor: pointer;
    white-space: nowrap;
    flex: none;
    transition: border-color var(--md-duration-fast) var(--md-ease-standard),
      box-shadow var(--md-duration-fast) var(--md-ease-standard);
  }
  .type-picker.compact .type-chip { min-height: 36px; }
  .type-chip .dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: var(--c);
    flex: none;
  }
  .type-chip.active {
    border-color: var(--md-accent);
    box-shadow: inset 0 0 0 1px var(--md-accent);
    font-weight: 600;
  }
</style>
