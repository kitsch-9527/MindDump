<script lang="ts">
  import { onMount } from "svelte";
  import { loadDates, typeFilter } from "../stores/capsuleStore";
  import { loadPermissions, permissions } from "../stores/appStore";
  import SearchBar from "../components/SearchBar.svelte";
  import QuickInputBar from "../components/QuickInputBar.svelte";
  import CapsuleTypePicker from "../components/CapsuleTypePicker.svelte";
  import CapsuleList from "../components/CapsuleList.svelte";
  import { Native } from "../bridge/native";

  let bannerDismissed = false;

  // Model auto-install overlay state
  let modelPhase: string = 'idle'
  let modelPercent: number | null = null
  let modelError: string | null = null
  let showModelOverlay = false

  onMount(async () => {
    loadDates();
    loadPermissions();
    const unsub = Native.on("dataChanged", () => {
      loadDates();
      loadPermissions();
    });

    // Check model status for auto-install overlay
    let modelStatus: any = null;
    try {
      modelStatus = await Native.isVoiceModelInstalled();
    } catch (e) {
      console.error("Home: isVoiceModelInstalled error", e);
      modelStatus = { installed: false };
    }
    if (!modelStatus.installed) {
      const archiveStatus = await Native.hasBundledModelArchive();
      if (archiveStatus.bundled) {
        showModelOverlay = true;
        startAutoInstall();
      } else {
        showModelOverlay = true;
        modelPhase = 'error';
        modelError = 'APK 中未找到捆绑模型文件，请前往设置页安装。';
      }
    }

    return unsub;
  });

  function startAutoInstall() {
    modelPhase = 'checking';
    modelPercent = null;

    const unsubStatus = Native.on('voiceModelStatus', (p: any) => {
      if (p?.phase) modelPhase = p.phase;
      if (p?.percent != null) modelPercent = p.percent;
      if (p?.error) {
        modelError = p.error;
        modelPhase = 'error';
      }
      if (p?.phase === 'ready') {
        unsubStatus();
        setTimeout(() => { showModelOverlay = false; }, 600);
      }
    });

    Native.installVoiceModel();
  }

  function retryInstall() {
    modelError = null;
    startAutoInstall();
  }

  function onQuickCaptureSaved() {
    loadDates();
  }

  function dismissBanner() {
    bannerDismissed = true;
  }

  function openSettings() {
    location.hash = "#/settings";
  }

  $: showBanner = !bannerDismissed && $permissions && hasPermissionIssues($permissions);

  function hasPermissionIssues(p: any): boolean {
    return !p.accessibilityEnabled || !p.overlayPermissionGranted || p.autostartStatus === 'NEEDS_ATTENTION';
  }

  function handleOpen(type: string) {
    Native.openPermissionSettings(type);
  }
</script>

<div class="flex flex-col h-full min-h-[100dvh] bg-background">
  <header class="bg-primary text-primary-foreground px-4 pt-[max(16px,env(safe-area-inset-top))] pb-4">
    <div class="flex items-center justify-between">
      <h1 class="text-xl font-bold">MindDump</h1>
      <div class="flex items-center gap-2">
        <button class="text-primary-foreground/80 hover:text-primary-foreground text-sm bg-transparent border-none cursor-pointer" on:click={() => location.hash = '#/recycle'}>回收站</button>
        <button class="text-primary-foreground/80 hover:text-primary-foreground text-sm bg-transparent border-none cursor-pointer" on:click={openSettings}>设置</button>
      </div>
    </div>
  </header>
  <SearchBar />
  <QuickInputBar on:saved={onQuickCaptureSaved} />
  <CapsuleTypePicker selected={$typeFilter} />
  <main class="flex-1 min-h-0 overflow-y-auto">
    {#if showBanner && $permissions}
      <div class="mx-4 mt-3 p-3 rounded-lg border border-amber-200 bg-amber-50 text-amber-900 text-sm space-y-2">
        <div class="flex items-center justify-between">
          <span class="font-semibold text-xs uppercase tracking-wide">需要权限</span>
          <button class="bg-transparent border-none text-amber-600 cursor-pointer text-lg leading-none p-0" on:click={dismissBanner}>&times;</button>
        </div>
        <div class="space-y-2">
          {#if !$permissions.accessibilityEnabled}
            <div class="flex items-center justify-between gap-2">
              <span>无障碍服务未启用</span>
              <button class="text-xs bg-amber-600 text-white rounded px-2 py-1 border-none cursor-pointer" on:click={() => handleOpen('accessibility')}>启用</button>
            </div>
          {/if}
          {#if !$permissions.overlayPermissionGranted}
            <div class="flex items-center justify-between gap-2">
              <span>悬浮窗权限未授予</span>
              <button class="text-xs bg-amber-600 text-white rounded px-2 py-1 border-none cursor-pointer" on:click={() => handleOpen('overlay')}>授予</button>
            </div>
          {/if}
          {#if $permissions.autostartStatus === 'NEEDS_ATTENTION'}
            <div class="flex items-center justify-between gap-2">
              <span>自启动权限需要处理</span>
              <button class="text-xs bg-amber-600 text-white rounded px-2 py-1 border-none cursor-pointer" on:click={() => handleOpen('autostart')}>检查</button>
            </div>
          {/if}
        </div>
        <button class="text-xs text-amber-700 underline bg-transparent border-none cursor-pointer" on:click={openSettings}>更多设置</button>
      </div>
    {/if}
    <CapsuleList />
  </main>
</div>

<!-- Model Install Overlay -->
{#if showModelOverlay}
  <div class="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-6">
    <div class="bg-card rounded-xl shadow-2xl p-8 max-w-sm w-full text-center space-y-5">
      <!-- Icon / Spinner -->
      {#if modelPhase === 'error'}
        <div class="w-16 h-16 mx-auto rounded-full bg-red-100 flex items-center justify-center">
          <span class="text-3xl text-red-500 font-bold">!</span>
        </div>
      {:else if modelPhase === 'ready'}
        <div class="w-16 h-16 mx-auto rounded-full bg-green-100 flex items-center justify-center">
          <span class="text-3xl text-green-500">&#10003;</span>
        </div>
      {:else}
        <div class="w-16 h-16 mx-auto rounded-full bg-muted flex items-center justify-center">
          <div class="w-8 h-8 border-3 border-primary border-t-transparent rounded-full animate-spin"></div>
        </div>
      {/if}

      <div class="space-y-2">
        <h2 class="text-xl font-semibold text-card-foreground">MindDump 设置</h2>
        <p class="text-sm text-muted-foreground">
          {#if modelPhase === 'checking'}
            正在检查模型文件...
          {:else if modelPhase === 'extracting'}
            正在解压语音模型...
          {:else if modelPhase === 'initializing'}
            正在加载语音引擎...
          {:else if modelPhase === 'ready'}
            语音模型已就绪
          {:else if modelPhase === 'error'}
            {modelError || '安装失败'}
          {:else}
            首次使用需解压约 163MB 模型文件
          {/if}
        </p>
        {#if modelPhase === 'idle' || modelPhase === 'checking'}
          <p class="text-xs text-muted-foreground">首次使用需解压约 163MB 模型文件</p>
        {/if}
      </div>

      <!-- Progress Bar -->
      {#if modelPercent != null}
        <div class="space-y-1">
          <div class="flex justify-between text-xs text-muted-foreground">
            <span>{modelPhase === 'extracting' ? '解压中' : ''}</span>
            <span>{modelPercent}%</span>
          </div>
          <div class="h-2.5 rounded-full bg-muted overflow-hidden">
            <div
              class="h-full bg-primary rounded-full transition-all duration-300 ease-out"
              style="width: {modelPercent}%"
            ></div>
          </div>
        </div>
      {:else if modelPhase === 'extracting'}
        <div class="space-y-1">
          <div class="h-2.5 rounded-full bg-muted overflow-hidden relative">
            <div class="absolute inset-0 bg-gradient-to-r from-transparent via-primary/40 to-transparent rounded-full animate-shimmer"></div>
          </div>
        </div>
      {/if}

      <!-- Error Actions -->
      {#if modelPhase === 'error'}
        <div class="flex gap-3">
          <button
            class="flex-1 rounded-md text-sm font-medium bg-primary text-primary-foreground hover:bg-primary/90 h-10 px-4 border-none cursor-pointer"
            on:click={retryInstall}
          >重试</button>
          <button
            class="flex-1 rounded-md text-sm font-medium border border-input bg-background hover:bg-accent hover:text-accent-foreground h-10 px-4 border border-input cursor-pointer"
            on:click={() => showModelOverlay = false}
          >跳过</button>
        </div>
      {/if}

      <!-- No bundled model prompt -->
      {#if modelPhase === 'error' && modelError?.includes('未找到捆绑模型')}
        <button
          class="w-full rounded-md text-sm font-medium bg-primary text-primary-foreground hover:bg-primary/90 h-10 px-4 border-none cursor-pointer"
          on:click={() => { location.hash = '#/settings'; }}
        >前往设置页</button>
      {/if}
    </div>
  </div>
{/if}

<style>
  .border-3 {
    border-width: 3px;
  }
</style>
