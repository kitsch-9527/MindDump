<script lang="ts">
  import { onMount } from "svelte";
  import { loadCapsule, capsule, markdown, todoItems, mediaItems, capsuleType, loading } from "../stores/editorStore";
  import { Native } from "../bridge/native";
  import EditorToolbar from "../components/EditorToolbar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import RichMarkdownField from "../components/RichMarkdownField.svelte";
  import TodoSection from "../components/TodoSection.svelte";
  import AttachmentTray from "../components/AttachmentTray.svelte";

  export let capsuleId: string;

  onMount(() => {
    loadCapsule(capsuleId);
  });

  function goBack() { location.hash = "#/home"; }

  async function handleAttach() {
    try {
      const media = await Native.pickMedia();
      if (media && media.length) {
        mediaItems.update(items => [...items, ...media]);
      }
    } catch (e) {
      console.error("Pick media failed", e);
    }
  }

  function handleAddTodo() {
    todoItems.update(items => [...items, { text: "", completed: false, order: items.length }]);
  }

  function handleToggleTodo(e: CustomEvent<number>) {
    const idx = e.detail;
    todoItems.update(items => {
      items[idx] = { ...items[idx], completed: !items[idx].completed };
      return items;
    });
    Native.toggleTodoItem(capsuleId, idx);
  }

  function handleRemoveTodo(e: CustomEvent<number>) {
    const idx = e.detail;
    todoItems.update(items => items.filter((_, i) => i !== idx));
    Native.deleteTodoItem(capsuleId, idx);
  }

  function handleTodoTextChange(e: CustomEvent<{ idx: number; text: string }>) {
    const { idx, text } = e.detail;
    todoItems.update(items => {
      items[idx] = { ...items[idx], text };
      return items;
    });
    Native.updateTodoItem(capsuleId, idx, text);
  }

  async function handleReorderTodo(e: CustomEvent<{ from: number; to: number }>) {
    const { from, to } = e.detail;
    todoItems.update(items => {
      const copy = [...items];
      const [moved] = copy.splice(from, 1);
      copy.splice(to, 0, moved);
      return copy;
    });
    Native.reorderTodoItems(capsuleId, from, to);
  }

  function handleRemoveMedia(e: CustomEvent<number>) {
    const idx = e.detail;
    mediaItems.update(items => items.filter((_, i) => i !== idx));
    Native.deleteMedia(capsuleId, idx);
  }

  function handleMarkdownChange(e: CustomEvent<{ markdown: string }>) {
    markdown.set(e.detail.markdown);
  }

  function handleTypeChange(e: CustomEvent<string>) {
    capsuleType.set(e.detail);
  }
</script>

<div class="editor">
  <EditorToolbar
    capsuleType={$capsuleType}
    on:back={goBack}
    on:attach={handleAttach}
    on:done={goBack}
  />

  {#if $loading}
    <div class="loading">Loading...</div>
  {:else}
    <div class="editor-body">
      <CapsuleTypePicker compact selected={$capsuleType} on:change={handleTypeChange} />
      <RichMarkdownField
        initialMarkdown={$markdown}
        placeholder="Start writing..."
        on:change={handleMarkdownChange}
      />
      <AttachmentTray items={$mediaItems} on:remove={handleRemoveMedia} on:add={handleAttach} />

      {#if $capsuleType === "ORANGE"}
        <TodoSection
          items={$todoItems}
          on:add={handleAddTodo}
          on:toggle={handleToggleTodo}
          on:remove={handleRemoveTodo}
          on:textChange={handleTodoTextChange}
          on:reorder={handleReorderTodo}
        />
      {/if}
    </div>
  {/if}
</div>

<style>
  .editor {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
  }
  .editor-body { flex: 1; overflow-y: auto; }
  .loading { padding: 24px; text-align: center; color: var(--md-secondary); }
</style>
