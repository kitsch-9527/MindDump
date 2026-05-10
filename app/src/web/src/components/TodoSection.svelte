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

<div class="p-3 border-t border-border bg-muted/50 rounded-b-lg">
  <h3 class="text-xs font-semibold text-muted-foreground mb-2 uppercase tracking-wide">任务</h3>
  <ul class="list-none">
    {#each items as item, idx (idx)}
      <li
        class="flex items-center gap-2 py-1.5 border-b border-border/50 {item.completed ? 'opacity-60' : ''}"
        draggable="true"
        on:dragstart={() => dragStart(idx)}
        on:dragover={dragOver}
        on:drop={() => drop(idx)}
      >
        <input type="checkbox" checked={item.completed} on:change={() => toggle(idx)} class="accent-[var(--md-orange)] h-5 w-5 shrink-0" />
        <input type="text" value={item.text}
          on:input={(e) => textChange(idx, e)}
          on:blur={(e) => {
            const target = e.target;
            dispatch("blur", { idx, text: target.value });
          }}
          class="flex-1 border-none bg-transparent text-sm text-foreground outline-none {item.completed ? 'line-through text-muted-foreground' : ''}" placeholder="新建任务..." />
        <button class="bg-transparent border-none text-muted-foreground hover:text-destructive text-lg cursor-pointer px-1" on:click={() => remove(idx)} aria-label="删除">×</button>
      </li>
    {/each}
  </ul>
  <button class="w-full text-center text-xs text-muted-foreground bg-transparent border border-dashed border-border rounded-lg py-2 mt-2 cursor-pointer hover:bg-muted" on:click={() => dispatch("add")}>+ 添加任务</button>
</div>
