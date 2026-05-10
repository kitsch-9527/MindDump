<script lang="ts">
  import { createEventDispatcher } from "svelte";
  import type { CapsuleItem } from "../stores/capsuleStore";

  export let capsule: CapsuleItem;

  const dispatch = createEventDispatcher();
  const stripeClass = `md-stripe-${capsule.capsuleType.toLowerCase()}`;
  const typeClass = `md-chip-${capsule.capsuleType.toLowerCase()}`;

  function formatTime(ts: number): string {
    const d = new Date(ts);
    return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }

  function previewText(content: string): string {
    return content.replace(/[*#\-\d.]/g, "").trim().slice(0, 120);
  }

  const todoProgress = capsule.todoItems?.length
    ? `${capsule.todoItems.filter(t => t.completed).length}/${capsule.todoItems.length}`
    : "";
</script>

<!-- svelte-ignore a11y-no-static-element-interactions a11y-click-events-have-key-events -->
<div
  class="border-l-[4px] bg-card text-card-foreground shadow-sm px-4 py-3 mx-2 my-1 rounded-r-lg cursor-pointer active:scale-[0.98] transition-transform {stripeClass}"
  role="button"
  tabindex="0"
  on:click={() => dispatch("open")}
  on:keydown={(e) => e.key === 'Enter' && dispatch("open")}
>
  <div>
    <p class="text-sm text-foreground leading-relaxed line-clamp-3">{previewText(capsule.content)}</p>
    <div class="flex items-center gap-2 mt-1.5 text-xs text-muted-foreground">
      <span>{formatTime(capsule.updatedAt)}</span>
      {#if todoProgress}
        <span class="font-semibold text-[var(--md-orange)]">{todoProgress}</span>
      {/if}
      <span class="inline-flex items-center rounded-full border px-2 py-0.5 text-[10px] font-semibold {typeClass}">{capsule.capsuleType}</span>
    </div>
  </div>
  {#if capsule.mediaItems?.length}
    <div class="flex gap-1 mt-2 overflow-x-auto">
      {#each capsule.mediaItems.slice(0, 3) as media}
        {#if media.uri}
          <img src={media.uri} alt="" class="w-12 h-12 rounded-md object-cover border border-border shrink-0" />
        {/if}
      {/each}
    </div>
  {/if}
</div>
