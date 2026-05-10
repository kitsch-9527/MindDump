<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { TodoItemJson } from "../stores/capsuleStore";

  export let items: TodoItemJson[] = [];

  const dispatch = createEventDispatcher();
  let dragIdx: number | null = null;

  function toggle(idx: number) { dispatch("toggle", idx); }
  function remove(idx: number) { dispatch("remove", idx); }
  function textChange(idx: number, e: Event) {
    dispatch("textChange", { idx, text: (e.target as HTMLInputElement).value });
  }
  function dragStart(idx: number) { dragIdx = idx; }
  function dragOver(e: DragEvent) { e.preventDefault(); }
  function drop(idx: number) {
    if (dragIdx !== null && dragIdx !== idx) {
      dispatch("reorder", { from: dragIdx, to: idx });
    }
    dragIdx = null;
  }
</script>

<div class="todo-section">
  <h3 class="todo-header">Tasks</h3>
  <ul class="todo-list">
    {#each items as item, idx (idx)}
      <li
        class="todo-row"
        class:completed={item.completed}
        draggable="true"
        on:dragstart={() => dragStart(idx)}
        on:dragover={dragOver}
        on:drop={() => drop(idx)}
      >
        <input type="checkbox" checked={item.completed} on:change={() => toggle(idx)} class="todo-checkbox" />
        <input type="text" value={item.text} on:input={(e) => textChange(idx, e)} class="todo-text" placeholder="New task..." />
        <button class="todo-delete" on:click={() => remove(idx)} aria-label="Delete">×</button>
      </li>
    {/each}
  </ul>
  <button class="todo-add" on:click={() => dispatch("add")}>+ Add task</button>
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
    padding: 6px 0;
    border-bottom: 1px solid var(--md-divider-hairline);
  }
  .todo-row.completed .todo-text {
    text-decoration: line-through;
    color: var(--md-secondary);
  }
  .todo-checkbox { width: 20px; height: 20px; accent-color: var(--md-orange); }
  .todo-text {
    flex: 1;
    border: none;
    background: none;
    font-size: 14px;
    color: var(--md-primary);
    outline: none;
    padding: 4px;
  }
  .todo-delete {
    background: none;
    border: none;
    color: var(--md-secondary);
    font-size: 18px;
    cursor: pointer;
    padding: 0 4px;
  }
  .todo-add {
    background: none;
    border: 1px dashed var(--md-divider);
    color: var(--md-secondary);
    font-size: 13px;
    cursor: pointer;
    padding: 8px;
    width: 100%;
    text-align: center;
    border-radius: 8px;
    margin-top: 8px;
  }
</style>
