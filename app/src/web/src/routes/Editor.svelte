<script lang="ts">
  import { onMount } from "svelte";
  import { loadCapsule, capsule, markdown, mediaItems, capsuleType, loading, flushPendingSave } from "../stores/editorStore";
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

  async function goBack() {
    await flushPendingSave();
    location.hash = "#/home";
  }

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
    const updatedCapsule = Native.addTodoItem(capsuleId, "");
    if (updatedCapsule) capsule.set(updatedCapsule);
  }

  function handleToggleTodo(e: CustomEvent<number>) {
    const idx = e.detail;
    const updatedCapsule = Native.toggleTodoItem(capsuleId, idx);
    if (updatedCapsule) capsule.set(updatedCapsule);
  }

  function handleRemoveTodo(e: CustomEvent<number>) {
    const idx = e.detail;
    const updatedCapsule = Native.deleteTodoItem(capsuleId, idx);
    if (updatedCapsule) capsule.set(updatedCapsule);
  }

  function handleReorderTodo(e: CustomEvent<{ from: number; to: number }>) {
    const { from, to } = e.detail;
    const updatedCapsule = Native.reorderTodoItems(capsuleId, from, to);
    if (updatedCapsule) capsule.set(updatedCapsule);
  }

  // Text change: optimistic UI update, sync on blur
  function handleTodoTextChange(e: CustomEvent<{ idx: number; text: string }>) {
    const { idx, text } = e.detail;
    capsule.update(c => {
      if (!c) return c;
      const items = [...c.todoItems];
      if (items[idx]) items[idx] = { ...items[idx], text };
      return { ...c, todoItems: items };
    });
  }

  function handleTodoBlur(e: CustomEvent<{ idx: number; text: string }>) {
    const { idx, text } = e.detail;
    const updatedCapsule = Native.updateTodoItem(capsuleId, idx, text);
    if (updatedCapsule) capsule.set(updatedCapsule);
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

<div class="flex flex-col h-full bg-background">
  <EditorToolbar on:back={goBack} on:attach={handleAttach} on:done={goBack} />

  {#if $loading}
    <div class="flex-1 flex items-center justify-center text-muted-foreground text-sm">加载中...</div>
  {:else}
    <div class="flex-1 overflow-y-auto px-4 py-4 space-y-4">
      <CapsuleTypePicker compact selected={$capsuleType} on:change={handleTypeChange} />
      <RichMarkdownField
        initialMarkdown={$markdown}
        placeholder="开始写作..."
        on:change={handleMarkdownChange}
      />
      <AttachmentTray items={$mediaItems} on:remove={handleRemoveMedia} on:add={handleAttach} />

      {#if $capsuleType === "ORANGE"}
        <TodoSection
          items={$capsule?.todoItems || []}
          on:add={handleAddTodo}
          on:toggle={handleToggleTodo}
          on:remove={handleRemoveTodo}
          on:textChange={handleTodoTextChange}
          on:blur={handleTodoBlur}
          on:reorder={handleReorderTodo}
        />
      {/if}
    </div>
  {/if}
</div>
