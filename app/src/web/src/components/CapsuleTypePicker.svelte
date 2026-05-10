<script lang="ts">
  import Badge from "$lib/components/ui/badge/badge.svelte";

  let { compact = false, selected = "ALL", onchange }: {
    compact?: boolean;
    selected?: string;
    onchange?: (t: string) => void;
  } = $props();

  const types = ["ALL", "IMPORTANT", "TODO", "FLASH", "CHAT", "INSPIRATION"];

  const badgeVariants: Record<string, string> = {
    ALL: "secondary",
    IMPORTANT: "important",
    TODO: "todo",
    FLASH: "flash",
    CHAT: "chat",
    INSPIRATION: "inspiration",
  };

  function select(t: string) {
    onchange?.(t);
  }
</script>

<div class="flex gap-1.5 px-4 py-2 overflow-x-auto {compact ? 'px-2 py-1' : ''}">
  {#each types as t}
    <button
      class="inline-flex items-center rounded-full px-3 py-1.5 text-xs font-semibold whitespace-nowrap border-none cursor-pointer transition-all {selected === t ? 'opacity-100 ring-2 ring-ring ring-offset-1' : 'opacity-60 hover:opacity-85'}"
      onclick={() => select(t)}
    >
      {#if t === "ALL"}
        全部
      {:else}
        <Badge variant={badgeVariants[t] as any}>{t}</Badge>
      {/if}
    </button>
  {/each}
</div>
