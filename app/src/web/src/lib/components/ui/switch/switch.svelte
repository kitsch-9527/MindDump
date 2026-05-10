<script lang="ts">
  import { cn } from '$lib/utils.js'
  export let checked = false
  export let disabled = false
  export let id = ''
</script>

<div class="flex items-center space-x-2">
  <button
    role="switch"
    {id}
    aria-checked={checked}
    {disabled}
    class={cn(
      "peer inline-flex h-[24px] w-[44px] shrink-0 cursor-pointer items-center rounded-full border-2 border-transparent transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background disabled:cursor-not-allowed disabled:opacity-50",
      checked ? "bg-primary" : "bg-input"
    )}
    on:click={() => { if (!disabled) checked = !checked; }}
  >
    <span
      class={cn(
        "pointer-events-none block h-5 w-5 rounded-full bg-background shadow-lg ring-0 transition-transform",
        checked ? "translate-x-5" : "translate-x-0"
      )}
    />
  </button>
  {#if $$slots.default}
    <label for={id} class="text-sm font-medium leading-none">
      <slot />
    </label>
  {/if}
</div>
