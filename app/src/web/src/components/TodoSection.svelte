<script lang="ts">
  import { createEventDispatcher, tick } from "svelte";
  import type { TodoItemJson } from "../stores/capsuleStore";

  /** local 标记由 editorStore 注入：空白占位行仅存前端，输入首个字符后才进正文。
   *  轨是正文的派生视图（25 号 X5）：这里的操作只改 store 里的 markdown，没有待办专用 RPC。 */
  type TodoRow = TodoItemJson & { local?: boolean };

  export let items: TodoRow[] = [];

  const dispatch = createEventDispatcher();
  let dragIdx: number | null = null;
  let textInputs: (HTMLInputElement | null)[] = [];

  // Editor.svelte 注释承诺的「新增行聚焦由 TodoSection 内部处理」：末尾出现占位行时自动聚焦
  $: if (items.length > 0 && items[items.length - 1].local) {
    const last = items.length - 1;
    void tick().then(() => textInputs[last]?.focus());
  }

  function toggle(idx: number) { dispatch("toggle", idx); }
  function remove(idx: number) { dispatch("remove", idx); }
  function textChange(idx: number, e: Event) {
    dispatch("textChange", { idx, text: (e.target as HTMLInputElement).value });
  }
  function dragStart(idx: number) { dragIdx = idx; }
  function dragEnd() { dragIdx = null; }
  function dragOver(e: DragEvent) { e.preventDefault(); }
  function drop(idx: number) {
    if (dragIdx !== null && dragIdx !== idx) {
      dispatch("reorder", { from: dragIdx, to: idx });
    }
    dragIdx = null;
  }
</script>

<!-- 08 号 T2.3：待办轨重做 —— 18px 圆角方勾选框（160ms 填充 + 240ms 删除线）、
     整行拖拽视觉（elevation + scale）、虚线添加行、44px 命中。store 逻辑不动。 -->
<div class="todo-section">
  <h3 class="todo-header">待办清单</h3>
  <ul class="todo-list">
    {#each items as item, idx (idx)}
      <li
        class="todo-row"
        class:completed={item.completed}
        class:dragging={dragIdx === idx}
        draggable="true"
        on:dragstart={() => dragStart(idx)}
        on:dragend={dragEnd}
        on:dragover={dragOver}
        on:drop={() => drop(idx)}
      >
        <label class="todo-check">
          <input
            type="checkbox"
            checked={item.completed}
            on:change={() => toggle(idx)}
          />
          <span class="box" aria-hidden="true">
            <svg viewBox="0 0 24 24"><path d="M9 16.2L4.8 12l-1.4 1.4L9 19 21 7l-1.4-1.4z"/></svg>
          </span>
        </label>
        <input
          type="text"
          value={item.text}
          on:input={(e) => textChange(idx, e)}
          on:blur={() => dispatch("blur", idx)}
          bind:this={textInputs[idx]}
          class="todo-text"
          placeholder="新待办…"
        />
        <button class="todo-delete" on:click={() => remove(idx)} aria-label="删除待办">×</button>
      </li>
    {/each}
  </ul>
  <button class="todo-add" on:click={() => dispatch("add")}>+ 添加待办</button>
</div>

<style>
  .todo-section {
    padding: 12px 16px;
    border-top: 1px solid var(--md-divider);
    background: var(--md-meta-bar);
  }
  .todo-header {
    font-size: 13px;
    font-weight: 600;
    color: var(--md-secondary);
    margin-bottom: 8px;
  }
  .todo-list { list-style: none; }
  .todo-row {
    display: flex;
    align-items: center;
    gap: 8px;
    min-height: 44px;
    border-bottom: 1px solid var(--md-divider-hairline);
    border-radius: 10px;
    transition:
      transform 140ms var(--md-ease-standard),
      box-shadow 140ms var(--md-ease-standard),
      background var(--md-duration-fast) var(--md-ease-standard);
  }
  /* 整行拖拽视觉（08 号 §11.2 B2）：抬升 + 微放大 */
  .todo-row.dragging {
    transform: scale(1.02);
    box-shadow: 0 6px 16px rgba(0, 0, 0, 0.18);
    background: var(--md-surface);
  }
  /* ── 18px 圆角方勾选框：160ms 填充 ─────────────────────────────── */
  .todo-check {
    position: relative;
    flex: none;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 44px; /* 44px 命中列（视觉 box 居中） */
    height: 44px;
    cursor: pointer;
  }
  .todo-check input {
    position: absolute;
    opacity: 0;
    width: 1px;
    height: 1px;
    margin: 0;
  }
  .todo-check .box {
    width: 18px;
    height: 18px;
    border-radius: 5px;
    border: 1.5px solid var(--md-fg3);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: transparent;
    transition:
      background 160ms var(--md-ease-standard),
      border-color 160ms var(--md-ease-standard);
  }
  .todo-check .box svg {
    width: 12px;
    height: 12px;
    fill: #fff;
    opacity: 0;
    transform: scale(0.6);
    transition:
      opacity 160ms var(--md-ease-standard),
      transform 160ms var(--md-ease-standard);
  }
  .todo-check input:checked + .box {
    background: var(--md-orange);
    border-color: var(--md-orange);
  }
  .todo-check input:checked + .box svg {
    opacity: 1;
    transform: scale(1);
  }
  /* ── 文本行：勾选后 240ms 删除线淡入 ───────────────────────────── */
  .todo-text {
    flex: 1;
    min-height: 44px;
    border: none;
    background: none;
    font-size: 14px;
    color: var(--md-primary);
    outline: none;
    padding: 4px;
  }
  .todo-row.completed .todo-text {
    color: var(--md-secondary);
    text-decoration: line-through;
    text-decoration-color: var(--md-fg3);
    transition: text-decoration-color 240ms var(--md-ease-standard);
  }
  .todo-delete {
    background: none;
    border: none;
    color: var(--md-secondary);
    font-size: 18px;
    cursor: pointer;
    padding: 0 4px;
    min-width: 36px;
    min-height: 44px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }
  .todo-add {
    background: none;
    border: 1px dashed var(--md-divider);
    color: var(--md-secondary);
    font-size: 13px;
    cursor: pointer;
    min-height: 44px;
    padding: 8px;
    width: 100%;
    text-align: center;
    border-radius: 8px;
    margin-top: 8px;
  }
  .todo-add:active { background: var(--md-divider); }
</style>
