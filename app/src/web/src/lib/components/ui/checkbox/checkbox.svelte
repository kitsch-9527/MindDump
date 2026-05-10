<script lang="ts">
  import { cn } from '$lib/utils.js'
  export let checked = false
  export let disabled = false
  export let id = ''
</script>

<div class="flex items-center space-x-2">
  <input
    {id}
    type="checkbox"
    bind:checked
    {disabled}
    class={cn(
      "h-4 w-4 shrink-0 rounded-sm border border-primary ring-offset-background focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50",
      "accent-primary"
    )}
    on:change
    on:click
  />
  {#if $$slots.default}
    <label for={id} class="text-sm font-medium leading-none peer-disabled:cursor-not-allowed peer-disabled:opacity-50">
      <slot />
    </label>
  {/if}
</div>
