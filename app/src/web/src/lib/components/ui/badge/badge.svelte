<script lang="ts">
  import { cn } from '$lib/utils.js'

  let { variant = 'default', children }: {
    variant?: 'default' | 'secondary' | 'destructive' | 'outline' | 'important' | 'todo' | 'flash' | 'chat' | 'inspiration';
    children?: import('svelte').Snippet;
  } = $props();
</script>

<span
  class={cn(
    "inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold transition-colors focus:outline-none focus:ring-2 focus:ring-ring focus:ring-offset-2",
    variant === 'default' && "border-transparent bg-primary text-primary-foreground hover:bg-primary/80",
    variant === 'secondary' && "border-transparent bg-secondary text-secondary-foreground hover:bg-secondary/80",
    variant === 'destructive' && "border-transparent bg-destructive text-destructive-foreground hover:bg-destructive/80",
    variant === 'outline' && "text-foreground",
    variant === 'important' && "border-transparent text-white bg-[var(--md-important)]",
    variant === 'todo' && "border-transparent text-white bg-[var(--md-todo)]",
    variant === 'flash' && "border-transparent text-white bg-[var(--md-flash)]",
    variant === 'chat' && "border-transparent text-white bg-[var(--md-chat)]",
    variant === 'inspiration' && "border-transparent text-white bg-[var(--md-inspiration)]",
  )}
>
  {@render children?.()}
</span>
