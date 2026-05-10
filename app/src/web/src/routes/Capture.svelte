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

<div class="flex flex-col h-full bg-background">
  <header class="flex items-center gap-3 px-4 pt-safe pb-4 bg-primary text-primary-foreground">
    <button class="bg-transparent border-none text-primary-foreground text-xl cursor-pointer p-1" on:click={() => location.hash = "#/home"} aria-label="Back">←</button>
    <h1 class="text-lg font-semibold">Quick Capture</h1>
  </header>
  <div class="flex-1 pt-4">
    <CapsuleTypePicker compact selected={capsuleTypeValue} on:change={(e) => capsuleTypeValue = e.detail} />
    <QuickInputBar on:submit={handleSubmit} />
  </div>
</div>
