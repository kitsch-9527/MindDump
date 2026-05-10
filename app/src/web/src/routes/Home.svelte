<script lang="ts">
  import { onMount } from "svelte";
  import { loadDates, typeFilter } from "../stores/capsuleStore";
  import SearchBar from "../components/SearchBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import CapsuleList from "../components/CapsuleList.svelte";
  import { Native } from "../bridge/native";

  onMount(() => {
    loadDates();
    const unsub = Native.on("dataChanged", () => loadDates());
    return unsub;
  });

  function openCapture() {
    location.hash = "#/capture?source=home";
  }
</script>

<div class="flex flex-col h-full min-h-[100dvh] bg-background">
  <header class="bg-primary text-primary-foreground px-4 pt-[max(16px,env(safe-area-inset-top))] pb-4">
    <div class="flex items-center justify-between">
      <h1 class="text-xl font-bold">MindDump</h1>
      <a href="#/settings" class="text-primary-foreground/80 hover:text-primary-foreground text-sm">Settings</a>
    </div>
  </header>
  <SearchBar />
  <CapsuleTypePicker selected={$typeFilter} />
  <main class="flex-1 min-h-0 overflow-y-auto">
    <CapsuleList />
  </main>
  <button
    class="fixed bottom-[max(24px,env(safe-area-inset-bottom))] right-6 w-14 h-14 rounded-full bg-primary text-primary-foreground shadow-lg hover:bg-primary/90 active:scale-95 transition-transform flex items-center justify-center text-3xl z-10"
    on:click={openCapture}
    aria-label="New capsule"
  >+</button>
</div>
