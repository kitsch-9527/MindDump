<script lang="ts">
  export let open = false;
  export let title = "";
  export let message = "";
  export let actionLabel = "去开启";
  export let onAction: () => void;
  export let onDismiss: () => void;
</script>

{#if open}
  <div
    class="perm-prompt-mask"
    role="presentation"
    on:click={(event) => {
      if (event.target === event.currentTarget) onDismiss();
    }}
    on:keydown={(event) => {
      if (event.key === "Escape") onDismiss();
    }}
  >
    <div
      class="perm-prompt"
      role="dialog"
      aria-modal="true"
      aria-label={title}
    >
      <h3>{title}</h3>
      <p>{message}</p>
      <div class="perm-prompt-actions">
        <button type="button" on:click={onDismiss}>稍后</button>
        <button class="primary" type="button" on:click={onAction}>{actionLabel}</button>
      </div>
    </div>
  </div>
{/if}

<style>
  .perm-prompt-mask {
    position: fixed;
    inset: 0;
    z-index: 30;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 24px;
    background: rgb(0 0 0 / 0.28);
  }
  .perm-prompt {
    width: min(360px, 100%);
    padding: 18px;
    border-radius: 16px;
    background: var(--md-paper);
    color: var(--md-primary);
    box-shadow: 0 16px 40px rgb(0 0 0 / 0.2);
  }
  h3 {
    margin: 0 0 8px;
    font-size: 16px;
  }
  p {
    margin: 0;
    font-size: 13px;
    line-height: 1.55;
    color: var(--md-secondary);
  }
  .perm-prompt-actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
    margin-top: 16px;
  }
  .perm-prompt-actions button {
    min-height: 44px;
    padding: 0 16px;
    border: 1px solid var(--md-divider-strong);
    border-radius: 999px;
    background: none;
    color: var(--md-fg);
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
  }
  .perm-prompt-actions button.primary {
    border-color: var(--md-accent);
    background: var(--md-accent);
    color: #fff;
  }
</style>
