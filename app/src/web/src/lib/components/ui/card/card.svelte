<script lang="ts">
  import { cn } from '$lib/utils.js'
</script>

<div class={cn("rounded-lg border bg-card text-card-foreground shadow-sm", $$props.class ?? '')}>
  <slot />
</div>
