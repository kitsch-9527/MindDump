<script lang="ts">
  import { onMount } from 'svelte'
  import { Native } from '../bridge/native'

  let settings: any = {}
  let saving = false

  onMount(async () => {
    settings = await Native.getSettings()
  })

  async function save() {
    saving = true
    try {
      await Native.updateSettings(settings)
      location.hash = '#/settings'
    } finally {
      saving = false
    }
  }

  function goBack() {
    location.hash = '#/settings'
  }

  function notePathPrefixFallback(v: string): string {
    return v || 'MindDump/'
  }

  function multiFileFormatFallback(v: string): string {
    return v || 'mindump-{date}.md'
  }

  const datePlaceholder = 'mindump-{date}.md'

  $: pathPreview = `${notePathPrefixFallback(settings.notePathPrefix)}${multiFileFormatFallback(settings.multiFileFormat).replace('{date}', new Date().toISOString().slice(0, 10).replace(/-/g, ''))}`

  function periodicSyncLabel(v: number): string {
    return v === 0 ? '关闭' : `${v}秒`
  }

  let importJsonText = ''
  let importFeedback = ''
  let importing = false

  async function handleImport() {
    importFeedback = ''
    importing = true
    try {
      const parsed = JSON.parse(importJsonText)
      if (typeof parsed !== 'object' || parsed === null) throw new Error()
      const api = parsed.api
      const apiToken = parsed.apiToken
      const vault = parsed.vault
      if (typeof api !== 'string' || !api) throw new Error('缺少 api')
      if (typeof apiToken !== 'string' || !apiToken) throw new Error('缺少 apiToken')
      if (typeof vault !== 'string' || !vault) throw new Error('缺少 vault')

      settings.fnsServerUrl = api
      settings.fnsToken = apiToken
      settings.fnsVault = vault

      saving = true
      try {
        await Native.updateSettings(settings)
        importFeedback = '配置已导入并保存'
        importJsonText = ''
      } finally {
        saving = false
      }
    } catch (e) {
      const msg = e instanceof Error ? e.message : '格式错误'
      importFeedback = `导入失败: ${msg}`
    } finally {
      importing = false
    }
  }
</script>

<div class="flex flex-col h-full bg-background">
  <header class="flex items-center gap-3 px-4 pt-[max(16px,env(safe-area-inset-top))] pb-4 bg-primary text-primary-foreground">
    <button class="bg-transparent border-none text-primary-foreground text-xl cursor-pointer p-1" on:click={goBack} aria-label="Back">←</button>
    <h1 class="text-lg font-semibold">同步设置</h1>
  </header>

  <div class="flex-1 overflow-y-auto p-4 space-y-6 max-w-lg mx-auto w-full">

    <!-- 导入配置 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">导入配置</h2>
      <p class="text-sm text-muted-foreground">粘贴 Fast Note Sync 服务端的 JSON 配置（包含 api、apiToken、vault）</p>
      <textarea
        bind:value={importJsonText}
        placeholder={`{"api":"https://...","apiToken":"...","vault":"..."}`}
        rows="4"
        class="flex w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50 font-mono"
      ></textarea>
      <button
        class="inline-flex items-center justify-center whitespace-nowrap rounded-md text-sm font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 bg-primary text-primary-foreground hover:bg-primary/90 h-10 px-4 py-2"
        on:click={handleImport}
        disabled={importing || !importJsonText.trim()}
      >{importing ? '导入中...' : '导入并保存'}</button>
      {#if importFeedback}
        <p class="text-sm" class:text-green-600={importFeedback.startsWith('配置已导入')} class:text-red-500={importFeedback.startsWith('导入失败')}>{importFeedback}</p>
      {/if}
    </section>

    <!-- 基本连接 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">基本连接</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.enableFnsSync} class="accent-primary h-4 w-4" />
        启用同步
      </label>
      <div class="space-y-2">
        <div>
          <label for="fnsUrl" class="text-sm text-muted-foreground block mb-1">服务器 URL</label>
          <input id="fnsUrl" type="text" bind:value={settings.fnsServerUrl} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" />
        </div>
        <div>
          <label for="fnsVault" class="text-sm text-muted-foreground block mb-1">Vault 名称</label>
          <input id="fnsVault" type="text" bind:value={settings.fnsVault} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" />
        </div>
        <div>
          <label for="fnsToken" class="text-sm text-muted-foreground block mb-1">认证 Token</label>
          <input id="fnsToken" type="password" bind:value={settings.fnsToken} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" />
        </div>
        <div>
          <label for="syncMode" class="text-sm text-muted-foreground block mb-1">同步模式</label>
          <select id="syncMode" bind:value={settings.syncMode} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50">
            <option value="REALTIME_WS">WebSocket 实时</option>
            <option value="REST_ONLY">REST 仅拉取</option>
            <option value="HYBRID">混合模式</option>
          </select>
        </div>
        <div>
          <label for="fnsClientDeviceName" class="text-sm text-muted-foreground block mb-1">设备名称</label>
          <input id="fnsClientDeviceName" type="text" bind:value={settings.fnsClientDeviceName} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" placeholder="留空自动使用系统设备名" />
        </div>
      </div>
    </section>

    <!-- 路径与格式 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">路径与格式</h2>
      <div class="space-y-2">
        <div>
          <label for="notePathPrefix" class="text-sm text-muted-foreground block mb-1">笔记路径前缀</label>
          <input id="notePathPrefix" type="text" bind:value={settings.notePathPrefix} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" placeholder="MindDump/" />
        </div>
        <div>
          <label for="multiFileFormat" class="text-sm text-muted-foreground block mb-1">Jot 文件格式</label>
          <input id="multiFileFormat" type="text" bind:value={settings.multiFileFormat} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" placeholder={datePlaceholder} />
        </div>
        <p class="text-xs text-muted-foreground">路径预览: <code class="bg-muted px-1 rounded text-foreground">{pathPreview}</code></p>
      </div>
    </section>

    <!-- 标签设置 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">标签设置</h2>
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.useFixedTag} disabled={!settings.enableFnsSync} class="accent-primary h-4 w-4" />
        使用固定标签
      </label>
      {#if settings.useFixedTag}
        <div class="space-y-2">
          <div>
            <label for="fixedTag" class="text-sm text-muted-foreground block mb-1">固定标签内容</label>
            <input id="fixedTag" type="text" bind:value={settings.fixedTag} disabled={!settings.enableFnsSync} class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" placeholder="无" />
          </div>
        </div>
      {/if}
      <label class="flex items-center gap-3 text-sm">
        <input type="checkbox" bind:checked={settings.enableTagsInFrontmatter} disabled={!settings.enableFnsSync} class="accent-primary h-4 w-4" />
        Frontmatter 标签
      </label>
    </section>

    <!-- 自动同步 -->
    <section class="rounded-lg border bg-card text-card-foreground shadow-sm p-4 space-y-3">
      <h2 class="text-lg font-semibold">自动同步</h2>
      <div class="space-y-2">
        <label class="flex items-center gap-3 text-sm">
          <input type="checkbox" bind:checked={settings.fnsAutoSyncOnHomeOpen} disabled={!settings.enableFnsSync} class="accent-primary h-4 w-4" />
          主页打开时同步
        </label>
        <label class="flex items-center gap-3 text-sm">
          <input type="checkbox" bind:checked={settings.fnsAutoSyncOnEditorOpen} disabled={!settings.enableFnsSync} class="accent-primary h-4 w-4" />
          编辑器打开时同步
        </label>
        <div>
          <label for="fnsPeriodicSyncIntervalSeconds" class="text-sm text-muted-foreground block mb-1">周期同步间隔: {periodicSyncLabel(settings.fnsPeriodicSyncIntervalSeconds)}</label>
          <input id="fnsPeriodicSyncIntervalSeconds" type="number" bind:value={settings.fnsPeriodicSyncIntervalSeconds} disabled={!settings.enableFnsSync} min="0" max="86400" class="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm ring-offset-background placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:opacity-50" placeholder="0" />
        </div>
      </div>
    </section>

    <button
      class="inline-flex items-center justify-center whitespace-nowrap rounded-md text-sm font-medium ring-offset-background transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 disabled:pointer-events-none disabled:opacity-50 bg-primary text-primary-foreground hover:bg-primary/90 h-10 px-4 py-2 w-full"
      on:click={save}
      disabled={saving}
    >{saving ? 'Saving...' : '保存设置'}</button>

  </div>
</div>
