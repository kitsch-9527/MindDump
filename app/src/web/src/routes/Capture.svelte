<script lang="ts">
  import { Native } from "../bridge/native";
  import QuickInputBar from "../components/QuickInputBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import { routeState, navigate } from "../stores/routeStore";

  // β1：保活挂载 —— source/traceId 来自顶层 trigger 事件写入的路由参数
  $: source = $routeState.params.get("source") || "home";
  $: traceId = $routeState.params.get("traceId") || "";

  let capsuleTypeValue: string = "BLUE";

  async function handleSubmit(e: CustomEvent<string>) {
    const text = e.detail;
    try {
      await Native.saveCapsule({
        content: text,
        capsuleType: capsuleTypeValue,
        source: source || "home",
        inputMethod: "manual",
      });
      navigate("#/home");
    } catch (err) {
      console.error("Save failed", err);
    }
  }
</script>

<div class="capture" data-testid="quick-capture-sheet">
  <header class="top-bar">
    <button class="back-btn" on:click={() => navigate("#/home")} aria-label="Back">←</button>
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
