<script lang="ts">
  import { onMount } from "svelte";
  import { loadArchivedDates, archivedDateGroups, removeArchivedCapsuleFromGroups, capsuleDisplayLabel } from "../stores/capsuleStore";
  import { Native } from "../bridge/native";

  let confirmClear = false;
  let loading = true;

  onMount(() => {
    loadArchivedDates();
    loading = false;
  });

  function formatDateLabel(dateStr: string): string {
    const d = new Date(dateStr);
    const now = new Date();
    const yesterday = new Date(now);
    yesterday.setDate(yesterday.getDate() - 1);
    if (dateStr === now.toISOString().slice(0, 10)) return "今天";
    if (dateStr === yesterday.toISOString().slice(0, 10)) return "昨天";
    return d.toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
  }

  function goBack() {
    location.hash = "#/home";
  }

  function handleRestore(id: string) {
    Native.restoreCapsule(id);
    removeArchivedCapsuleFromGroups(id);
  }

  function handlePermanentDelete(id: string) {
    Native.permanentlyDeleteCapsule(id);
    removeArchivedCapsuleFromGroups(id);
  }

  async function handleClearAll() {
    await Native.permanentlyDeleteAllArchived();
    archivedDateGroups.set([]);
    confirmClear = false;
  }
</script>

<div class="flex flex-col h-full min-h-[100dvh] bg-background">
  <header class="bg-destructive text-destructive-foreground px-4 pt-[max(16px,env(safe-area-inset-top))] pb-4">
    <div class="flex items-center justify-between">
      <button class="text-destructive-foreground/80 hover:text-destructive-foreground text-sm bg-transparent border-none cursor-pointer" on:click={goBack}>&lt; 返回</button>
      <h1 class="text-lg font-bold">回收站</h1>
      <div class="w-12"></div>
    </div>
  </header>

  <main class="flex-1 min-h-0 overflow-y-auto">
    {#if loading}
      <div class="px-6 py-12 text-center text-muted-foreground">
        <p>加载中...</p>
      </div>
    {:else if $archivedDateGroups.length === 0}
      <div class="px-6 py-12 text-center text-muted-foreground">
        <p>回收站为空。</p>
        <button class="text-sm text-primary underline bg-transparent border-none cursor-pointer mt-2" on:click={goBack}>返回主页</button>
      </div>
    {:else}
      {#each $archivedDateGroups as group (group.date)}
        <div class="mb-4">
          <h3 class="text-xs font-semibold text-muted-foreground uppercase tracking-wide px-4 pb-1 pt-3">{formatDateLabel(group.date)}</h3>
          {#each group.capsules as capsule (capsule.id)}
            <div class="relative mx-2 my-1 rounded-r-lg bg-card text-card-foreground shadow-sm border-l-[4px] px-4 py-3 {`md-stripe-${capsule.capsuleType.toLowerCase()}`}">
              <p class="text-sm text-foreground leading-relaxed line-clamp-2">{capsule.content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120)}</p>
              <div class="flex items-center gap-2 mt-1.5 text-xs text-muted-foreground">
                <span>{new Date(capsule.updatedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}</span>
                <span class="inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold text-white" style="background-color: var(--md-{capsule.capsuleType.toLowerCase()})">{capsuleDisplayLabel(capsule.capsuleType)}</span>
              </div>
              <div class="flex gap-2 mt-2">
                <button
                  class="flex-1 text-xs rounded-md bg-primary text-primary-foreground py-1.5 px-3 border-none cursor-pointer hover:bg-primary/90"
                  on:click={() => handleRestore(capsule.id)}
                >恢复</button>
                <button
                  class="flex-1 text-xs rounded-md bg-destructive text-destructive-foreground py-1.5 px-3 border-none cursor-pointer hover:bg-destructive/90"
                  on:click={() => handlePermanentDelete(capsule.id)}
                >永久删除</button>
              </div>
            </div>
          {/each}
        </div>
      {/each}

      <div class="px-4 pb-8 pt-2">
        {#if !confirmClear}
          <button
            class="w-full text-sm rounded-md border border-destructive text-destructive bg-transparent py-2 px-4 cursor-pointer hover:bg-destructive/10"
            on:click={() => confirmClear = true}
          >清空回收站</button>
        {:else}
          <div class="space-y-2">
            <p class="text-sm text-center text-muted-foreground">确定要永久删除所有已归档的胶囊吗？此操作不可撤销。</p>
            <div class="flex gap-2">
              <button
                class="flex-1 text-sm rounded-md bg-destructive text-destructive-foreground py-2 px-4 border-none cursor-pointer hover:bg-destructive/90"
                on:click={handleClearAll}
              >确认清空</button>
              <button
                class="flex-1 text-sm rounded-md border border-input bg-background py-2 px-4 cursor-pointer hover:bg-accent"
                on:click={() => confirmClear = false}
              >取消</button>
            </div>
          </div>
        {/if}
      </div>
    {/if}
  </main>
</div>
