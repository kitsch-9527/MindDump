<script lang="ts">
  import { cn } from '$lib/utils.js'
  export let value = ''
  export let placeholder = ''
  export let options: { value: string; label: string }[] = []
</script>

<select
  bind:value
  class={cn(
    "flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50",
    $$props.class ?? ''
  )}
  on:change
>
  {#if placeholder}
    <option value="" disabled>{placeholder}</option>
  {/if}
  {#each options as opt}
    <option value={opt.value}>{opt.label}</option>
  {/each}
</select>
