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

<!-- S3（D-11/15 §4.4 / 08 号 T1.8）：FilterChip = 中文语义名 + 7dp 色点；
     选中态 = 本类型色 tint(14%) + 同色描边(34%) + 语义墨色（替代统一 accent 描边）；
     色名英文不上 UI；aria-pressed 选中态语义（CP-7 修复）。 -->
<div class="type-picker" class:compact role="group" aria-label="胶囊类型">
  {#each CAPSULE_TYPES.filter((t) => includeAll || t.value !== "ALL") as t (t.value)}
    <button
      class="type-chip"
      class:active={selected === t.value}
      style={`--c:${t.colorVar}; --ink:${t.inkVar}`}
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
    gap: 6px;
    padding: 8px 16px;
    overflow-x: auto;
    scrollbar-width: none;
    /* 背景透明随语境：编辑页白卡/录入卡磨砂面板/首页 canvas 各自透出 */
    background: transparent;
    /* 右缘 18px 渐隐 = 横向溢出提示（-webkit- 双写，设计稿 §5.3） */
    -webkit-mask-image: linear-gradient(to right, #000 calc(100% - 18px), transparent);
    mask-image: linear-gradient(to right, #000 calc(100% - 18px), transparent);
  }
  .type-picker::-webkit-scrollbar { display: none; }
  .type-picker.compact { padding: 4px 8px; }
  .type-chip {
    position: relative;
    display: inline-flex;
    align-items: center;
    gap: 6px;
    min-height: 44px; /* 舒适态（编辑页筛选条） */
    padding: 0 12px;
    border-radius: var(--md-r-pill);
    border: 1px solid var(--md-divider-strong);
    background: transparent;
    color: var(--md-fg);
    font-size: 12.5px;
    font-weight: 500;
    cursor: pointer;
    white-space: nowrap;
    flex: none;
    transition:
      background var(--md-duration-fast) var(--md-ease-standard),
      border-color var(--md-duration-fast) var(--md-ease-standard),
      color var(--md-duration-fast) var(--md-ease-standard);
  }
  /* 紧凑态视觉 36px（--md-chip-h），命中区经透明外扩到 ≥44px（N1-10 教训） */
  .type-picker.compact .type-chip {
    min-height: var(--md-chip-h);
    height: var(--md-chip-h);
  }
  .type-picker.compact .type-chip::after {
    content: "";
    position: absolute;
    inset: -4px -2px; /* 上下外扩 4px → 命中高 ≥44px；左右 2px 不与相邻 chip 重叠 */
  }
  .type-chip .dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: var(--c);
    flex: none;
  }
  .type-chip.active {
    background: color-mix(in srgb, var(--c) 14%, transparent);
    border-color: color-mix(in srgb, var(--c) 34%, transparent);
    color: var(--ink);
    font-weight: 600;
  }
</style>
