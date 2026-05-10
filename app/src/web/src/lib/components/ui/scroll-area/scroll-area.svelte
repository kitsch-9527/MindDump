<script lang="ts">
  import { cn } from '$lib/utils.js'
</script>

<div class={cn("overflow-auto", $$props.class ?? '')}>
  <div class="h-full w-full">
    <slot />
  </div>
</div>
