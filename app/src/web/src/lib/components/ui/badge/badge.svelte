<script lang="ts">
  import { cn } from '$lib/utils.js'
  interface Props {
    variant?: 'default' | 'secondary' | 'destructive' | 'outline' | 'red' | 'orange' | 'yellow' | 'green' | 'blue';
    children?: import('svelte').Snippet;
  }

  let { variant = 'default', children }: Props = $props();
</script>

<span
  class={cn(
    "inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold transition-colors focus:outline-none focus:ring-2 focus:ring-ring focus:ring-offset-2",
    variant === 'default' && "border-transparent bg-primary text-primary-foreground hover:bg-primary/80",
    variant === 'secondary' && "border-transparent bg-secondary text-secondary-foreground hover:bg-secondary/80",
    variant === 'destructive' && "border-transparent bg-destructive text-destructive-foreground hover:bg-destructive/80",
    variant === 'outline' && "text-foreground",
    variant === 'red' && "border-transparent text-white bg-[var(--md-red)]",
    variant === 'orange' && "border-transparent text-white bg-[var(--md-orange)]",
    variant === 'yellow' && "border-transparent text-white bg-[var(--md-yellow)]",
    variant === 'green' && "border-transparent text-white bg-[var(--md-green)]",
    variant === 'blue' && "border-transparent text-white bg-[var(--md-blue)]",
  )}
>
  {@render children?.()}
</span>
