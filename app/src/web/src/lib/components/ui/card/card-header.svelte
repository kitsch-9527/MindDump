<script lang="ts">
  import { cn } from '$lib/utils.js'
  export let title = ''
</script>

<div class="flex flex-col space-y-1.5 p-6">
  {#if title}
    <h3 class="text-2xl font-semibold leading-none tracking-tight">{title}</h3>
  {/if}
  <slot />
</div>
