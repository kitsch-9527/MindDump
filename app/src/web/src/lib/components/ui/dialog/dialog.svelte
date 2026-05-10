<script lang="ts">
  import { cn } from '$lib/utils.js'
  export let open = false
  export let title = ''
</script>

{#if open}
  <!-- svelte-ignore a11y-click-events-have-key-events a11y-no-static-element-interactions -->
  <div
    class="fixed inset-0 z-50 flex items-center justify-center"
    on:click={() => open = false}
  >
    <div class="fixed inset-0 bg-black/50" />
    <!-- svelte-ignore a11y-click-events-have-key-events a11y-no-static-element-interactions -->
    <div
      class="relative z-50 w-full max-w-lg rounded-lg border bg-background p-6 shadow-lg"
      on:click|stopPropagation
    >
      {#if title}
        <h2 class="text-lg font-semibold leading-none tracking-tight mb-4">{title}</h2>
      {/if}
      <slot />
    </div>
  </div>
{/if}
