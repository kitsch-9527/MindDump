<script lang="ts">
  let { onback, onattach, ondone }: {
    onback?: () => void;
    onattach?: () => void;
    ondone?: () => void;
  } = $props();
</script>

<div class="flex items-center gap-3 px-4 pt-[max(12px,env(safe-area-inset-top))] pb-3 bg-primary text-primary-foreground">
  <button class="bg-transparent border-none text-primary-foreground text-lg cursor-pointer p-1.5 rounded-md hover:bg-white/15 min-w-[44px] min-h-[44px] flex items-center justify-center" onclick={onback} aria-label="返回">←</button>
  <span class="flex-1 text-center font-semibold text-base">编辑</span>
  <div class="flex gap-1">
    <button class="bg-transparent border-none text-primary-foreground text-lg cursor-pointer p-1.5 rounded-md hover:bg-white/15 min-w-[44px] min-h-[44px]" onclick={onattach} aria-label="附件">📎</button>
    <button class="bg-[var(--md-flash)] text-white border-none text-sm font-semibold cursor-pointer px-4 py-1.5 rounded-lg min-w-[44px] min-h-[44px]" onclick={ondone} aria-label="完成">完成</button>
  </div>
</div>
