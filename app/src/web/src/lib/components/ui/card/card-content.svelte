<script lang="ts">
  import { cn } from '$lib/utils.js'
</script>

<div class={cn("p-6 pt-0", $$props.class ?? '')}>
  <slot />
</div>
