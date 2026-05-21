<script lang="ts">
  import { onMount, onDestroy } from 'svelte'
  import { Native } from '../bridge/native'

  let settings: any = {}
  let saving = false
  let isRecording = false
  let partialText = ''
  let voiceLevel = 0

  let overlayGranted = false
  let a11yEnabled = false
  let autostartAllowed = false

  let unsubVoicePartial: (() => void) | null = null
  let unsubVoiceLevel: (() => void) | null = null

  onMount(async () => {
    settings = await Native.getSettings()
    overlayGranted = Native.checkOverlayPermission()
    a11yEnabled = Native.checkAccessibilityService()
    autostartAllowed = Native.checkAutostartPermission()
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

  function refreshPermissionStatus() {
    overlayGranted = Native.checkOverlayPermission()
    a11yEnabled = Native.checkAccessibilityService()
    autostartAllowed = Native.checkAutostartPermission()
  }

  function volKeyLabel(v: string): string {
    return v === 'volume_down' ? '音量下键' : '音量上键'
  }
</script>

<div class="flex flex-col h-full bg-background" data-testid="settings-page">
  <header class="flex items-center gap-3 px-4 pt-[max(16px,env(safe-area-inset-top))] pb-4 bg-primary text-primary-foreground">
    <button class="bg-transparent border-none text-primary-foreground text-xl cursor-pointer p-1" on:click={goHome} aria-label="Back">←</button>
    <h1 class="text-lg font-semibold">Settings</h1>
  </header>

  <div class="flex-1 overflow-y-auto p-4 space-y-6 max-w-lg mx-auto w-full">

    <!-- 权限管理 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">权限管理</h2>
      <div class="flex items-center justify-between text-sm">
        <span>悬浮窗权限</span>
        <span class="font-medium" class:text-green-600={overlayGranted} class:text-red-500={!overlayGranted}>
          {overlayGranted ? '✓ 已授予' : '✗ 未授予'}
        </span>
      </div>
      <div class="flex items-center justify-between text-sm">
        <span>无障碍服务</span>
        <span class="font-medium" class:text-green-600={a11yEnabled} class:text-amber-500={!a11yEnabled}>
          {a11yEnabled ? '✓ 已启用' : '⚠ 未启用'}
        </span>
      </div>
      <div class="flex items-center justify-between text-sm">
        <span>自启动权限</span>
        <span class="font-medium" class:text-green-600={autostartAllowed} class:text-amber-500={!autostartAllowed}>
          {autostartAllowed ? '✓ 已授予' : '⚠ 需设置'}
        </span>
      </div>
      <div class="flex gap-2 pt-1">
        <button class="inline-flex items-center justify-center rounded-md text-xs font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 border border-input bg-background hover:bg-accent hover:text-accent-foreground h-8 px-3" on:click={async () => { Native.requestOverlayPermission(); setTimeout(refreshPermissionStatus, 1500) }}>
          悬浮窗设置
        </button>
        <button class="inline-flex items-center justify-center rounded-md text-xs font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 border border-input bg-background hover:bg-accent hover:text-accent-foreground h-8 px-3" on:click={async () => { Native.openAccessibilitySettings(); setTimeout(refreshPermissionStatus, 1500) }}>
          无障碍设置
        </button>
        <button class="inline-flex items-center justify-center rounded-md text-xs font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 border border-input bg-background hover:bg-accent hover:text-accent-foreground h-8 px-3" on:click={async () => { Native.requestAutostartPermission(); setTimeout(refreshPermissionStatus, 1500) }}>
          自启动设置
        </button>
      </div>
    </section>

    <!-- 触发设置 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">触发设置</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.isVolumeTriggerEnabled} class="accent-primary h-4 w-4" />
        启用音量键
      </label>
      <div class="space-y-3 {!settings.isVolumeTriggerEnabled ? 'opacity-50 pointer-events-none' : ''}">
        <div>
          <label for="volKey" class="text-sm text-muted-foreground block mb-1">触发键: {volKeyLabel(settings.volumeTriggerKey)}</label>
          <select id="volKey" bind:value={settings.volumeTriggerKey} disabled={!settings.isVolumeTriggerEnabled} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50">
            <option value="volume_down">音量下键</option>
            <option value="volume_up">音量上键</option>
          </select>
        </div>
        <div>
          <label for="longPress" class="text-sm text-muted-foreground block mb-1">长按阈值: {settings.longPressThresholdMs}ms</label>
          <input id="longPress" type="range" bind:value={settings.longPressThresholdMs} min="50" max="2000" disabled={!settings.isVolumeTriggerEnabled} class="w-full" />
        </div>
        <div>
          <label for="autoRecordArm" class="text-sm text-muted-foreground block mb-1">自动录音延迟: {settings.volumeHoldAutorecordArmMs}ms</label>
          <input id="autoRecordArm" type="range" bind:value={settings.volumeHoldAutorecordArmMs} min="0" max="3000" step="100" disabled={!settings.isVolumeTriggerEnabled} class="w-full" />
        </div>
      </div>
    </section>

    <!-- 捕获设置 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">捕获设置</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.showSmartSidebarHandle} class="accent-primary h-4 w-4" />
        显示侧栏边缘句柄
      </label>
    </section>

    <!-- 图片管理 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">图片管理</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.autoCleanupImages} class="accent-primary h-4 w-4" />
        自动清理孤立图片
      </label>
    </section>

    <!-- FNS 同步设置 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4">
      <button
        data-testid="nav-sync-settings"
        class="flex items-center justify-between w-full bg-transparent border-none cursor-pointer text-left" on:click={() => location.hash = '#/settings/sync'}>
        <div class="space-y-1">
          <h2 class="text-lg font-semibold">FNS 同步设置</h2>
          <p class="text-sm text-muted-foreground">
            {settings.enableFnsSync ? '已启用' : '已关闭'}
            {#if settings.enableFnsSync && settings.fnsServerUrl}
              · {settings.fnsServerUrl}
            {/if}
          </p>
        </div>
        <span class="text-muted-foreground text-xl">&gt;</span>
      </button>
    </section>

    <!-- 语音调试 -->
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
