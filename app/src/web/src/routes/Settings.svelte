<script lang="ts">
  import { onMount, onDestroy } from 'svelte'
  import { Native } from '../bridge/native'

  let settings: any = {}
  let saving = false
  let isRecording = false
  let partialText = ''
  let voiceLevel = 0

  let unsubVoicePartial: (() => void) | null = null
  let unsubVoiceLevel: (() => void) | null = null

  onMount(async () => {
    settings = await Native.getSettings()
    unsubVoicePartial = Native.on('voicePartial', (p: any) => {
      if (p?.text) partialText = p.text
    })
    unsubVoiceLevel = Native.on('voiceLevel', (p: any) => {
      if (p?.level != null) voiceLevel = p.level
    })
  })

  onDestroy(() => {
    unsubVoicePartial?.()
    unsubVoiceLevel?.()
  })

  async function save() {
    saving = true
    try {
      await Native.updateSettings(settings)
    } finally {
      saving = false
    }
  }

  function goHome() {
    window.location.hash = '#/home'
  }

  async function startRecording() {
    isRecording = true
    partialText = ''
    voiceLevel = 0
    try { await Native.startVoiceCapture() } catch(e) { partialText = 'Error: ' + e; isRecording = false }
  }

  async function stopRecording() {
    isRecording = false
    try { const r = await Native.stopVoiceCapture(); if (r?.text) partialText = r.text } catch(e) { partialText = 'Error: ' + e }
  }
</script>

<div class="flex flex-col h-full bg-background">
  <header class="flex items-center gap-3 px-4 pt-safe pb-4 bg-primary text-primary-foreground">
    <button class="bg-transparent border-none text-primary-foreground text-xl cursor-pointer p-1" on:click={goHome} aria-label="Back">←</button>
    <h1 class="text-lg font-semibold">Settings</h1>
  </header>

  <div class="flex-1 overflow-y-auto p-4 space-y-6 max-w-lg mx-auto w-full">

    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">Volume Key Trigger</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.isVolumeTriggerEnabled} class="accent-primary h-4 w-4" />
        Enable volume key
      </label>
      <div class="space-y-1">
        <label for="longPress" class="text-sm text-muted-foreground">Long press: {settings.longPressThresholdMs}ms</label>
        <input id="longPress" type="range" bind:value={settings.longPressThresholdMs} min="200" max="2000" class="w-full" />
      </div>
    </section>

    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">Smart Sidebar</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.showSmartSidebarHandle} class="accent-primary h-4 w-4" />
        Show sidebar handle
      </label>
    </section>

    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">FNS Sync</h2>
      <div class="space-y-2">
        <div>
          <label for="fnsUrl" class="text-sm text-muted-foreground block mb-1">Server URL</label>
          <input id="fnsUrl" type="text" bind:value={settings.fnsServerUrl} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2" />
        </div>
        <div>
          <label for="fnsVault" class="text-sm text-muted-foreground block mb-1">Vault</label>
          <input id="fnsVault" type="text" bind:value={settings.fnsVault} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2" />
        </div>
        <div>
          <label for="fnsToken" class="text-sm text-muted-foreground block mb-1">Token</label>
          <input id="fnsToken" type="password" bind:value={settings.fnsToken} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2" />
        </div>
        <label class="flex items-center gap-3 text-sm pt-1">
          <input type="checkbox" bind:checked={settings.enableFnsSync} class="accent-primary h-4 w-4" />
          Enable sync
        </label>
      </div>
    </section>

    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">Voice Test</h2>
      <div class="flex gap-2">
        <button class="inline-flex items-center justify-center rounded-md text-sm font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 bg-primary text-primary-foreground hover:bg-primary/90 h-10 px-4 py-2" on:click={startRecording} disabled={isRecording}>Start Recording</button>
        <button class="inline-flex items-center justify-center rounded-md text-sm font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 border border-input bg-background hover:bg-accent hover:text-accent-foreground h-10 px-4 py-2" on:click={stopRecording} disabled={!isRecording}>Stop</button>
      </div>
      {#if voiceLevel > 0}
        <div class="h-2 rounded-full bg-muted overflow-hidden">
          <div class="h-full bg-primary rounded-full transition-all" style="width: {Math.min(voiceLevel * 200, 100)}%"></div>
        </div>
      {/if}
      {#if partialText}
        <p class="text-sm text-muted-foreground">Recognized: <strong class="text-foreground">{partialText}</strong></p>
      {/if}
    </section>

    <button
      class="inline-flex items-center justify-center whitespace-nowrap rounded-md text-sm font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 bg-primary text-primary-foreground hover:bg-primary/90 h-10 px-4 py-2 w-full"
      on:click={save}
      disabled={saving}
    >{saving ? 'Saving...' : 'Save Settings'}</button>

  </div>
</div>
