<script lang="ts">
  import { onMount } from "svelte";
  import { Native } from "../bridge/native";
  import QuickInputBar from "../components/QuickInputBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";

  export let source: string = "home";
  export let traceId: string = "";

  let capsuleTypeValue: string = "BLUE";

  onMount(() => {
    const unsub = Native.on("trigger", (payload) => {
      traceId = payload.traceId;
      source = payload.source;
    });
    return unsub;
  });

  async function handleSubmit(e: CustomEvent<string>) {
    const text = e.detail;
    try {
      const capsule = {
        id: "",
        content: text,
        capsuleType: capsuleTypeValue,
        tags: [],
        source,
        attributionSource: null,
        todoItems: [],
        mediaItems: [],
        createdAt: Date.now(),
        updatedAt: Date.now(),
      };
      await Native.saveCapsule(capsule);
      location.hash = "#/home";
    } catch (err) {
      console.error("Save failed", err);
    }
  }
</script>

<div class="capture" data-testid="capture-page">
  <header class="top-bar">
    <button class="back-btn" on:click={() => location.hash = "#/home"} aria-label="Back">←</button>
    <h1 class="title">Quick Capture</h1>
  </header>
  <div class="capture-body">
    <CapsuleTypePicker compact selected={capsuleTypeValue} on:change={(e) => capsuleTypeValue = e.detail} />
    <QuickInputBar on:submit={handleSubmit} />
  </div>
</div>

<style>
  .capture {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
  }
  .top-bar {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 16px;
    padding-top: max(16px, env(safe-area-inset-top));
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
  }
  .back-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 20px;
    cursor: pointer;
  }
  .title { font-size: 18px; font-weight: 600; }
  .capture-body { flex: 1; padding-top: 16px; }
</style>
