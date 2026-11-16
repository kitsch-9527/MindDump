<script lang="ts">
  import { onMount } from "svelte";
  import {
    Native,
    type AppSettingsJson,
    type PermissionId,
  } from "../bridge/native";
  import { applyAppearance } from "../lib/appearance";
  import { navigate } from "../stores/routeStore";
  import { CAPSULE_TYPES } from "../lib/typeLabels";
  import PermissionGroup from "../components/PermissionGroup.svelte";
  import PermissionPrompt from "../components/PermissionPrompt.svelte";
  import {
    openPermissionSettings,
    permissionError,
    permissionLoading,
    permissionSnapshot,
    refreshPermissions,
    requestPermission,
  } from "../stores/permissionStore";

  // ── α3 设置通道（08 号 §6.2 双方法 JSON 通道；11 号 C 团队填充完整 UI） ────────
  let settings: AppSettingsJson | null = null;
  let loadError: string | null = null;
  let savingKey: string | null = null;
  /** Debug 构建才显示「调试」组（组件调试页入口）。 */
  let debuggable = false;

  // 语音测试（原 Web 语音测试保留；P-ST-4 统一走 v2 桥）
  let isRecording = false;
  let partialText = "";
  let voiceLevel = 0;
  let isModelInstalled = false;
  let permissionBusyId: PermissionId | null = null;
  let featurePrompt: { id: PermissionId; title: string; message: string } | null = null;

  const unsubs: Array<() => void> = [];
  unsubs.push(
    Native.on("voicePartial", (p: any) => (partialText = p.text || "")),
    Native.on("voiceLevel", (p: any) => (voiceLevel = p.level ?? 0)),
    Native.on("voiceFinal", (p: any) => (partialText = p.text || "")),
    Native.on("voiceError", (p: any) => {
      partialText = "Error: " + (p.error || "unknown");
      isRecording = false;
    }),
  );

  onMount(() => {
    void (async () => {
      isModelInstalled = await Native.isVoiceModelInstalled().catch(() => false);
      debuggable = await Native.getAppInfo()
        .then((info) => !!info?.debuggable)
        .catch(() => false);
      try {
        settings = await Native.getSettings();
        applyAppearance(settings);
      } catch (e: any) {
        loadError = String(e?.message || e);
      }
    })();
    void refreshPermissions();
    return () => unsubs.forEach((u) => u());
  });

  async function handlePermissionAction(id: PermissionId) {
    if (permissionBusyId) return;
    const item = $permissionSnapshot?.items.find((entry) => entry.id === id);
    if (!item) return;
    permissionBusyId = id;
    try {
      if (item.action === "request") {
        await requestPermission(id);
      } else if (item.action === "open_settings") {
        await openPermissionSettings(id);
      } else {
        await refreshPermissions([id]);
      }
    } finally {
      permissionBusyId = null;
    }
  }

  // glassAlpha 热预览：拖动即写 CSS 变量（change 时才落库经桥）
  function applyGlassAlpha(v: number) {
    if (settings) settings = { ...settings, glassAlpha: v };
    document.documentElement.style.setProperty("--md-glass-alpha", String(v));
  }

  /** T_latch 以秒为单位展示/拖动（存储仍为毫秒，UI 层换算，无需数据迁移）。 */
  function formatSeconds(ms: number): string {
    const s = ms / 1000;
    return Number.isInteger(s) ? String(s) : s.toFixed(2).replace(/0+$/, "").replace(/\.$/, "");
  }

  async function patch(key: keyof AppSettingsJson, value: unknown) {
    savingKey = String(key);
    try {
      settings = await Native.updateSettings({ [key]: value } as any);
      // 主题 / 玻璃透明度：统一走 appearance 落地（与冷启动 bootstrap 同一实现）
      if (key === "glassAlpha" || key === "theme") applyAppearance(settings);
      void maybePromptAccessibility(key, value);
    } catch (e: any) {
      console.error("updateSettings failed", e);
    } finally {
      savingKey = null;
    }
  }

  async function maybePromptAccessibility(
    key: keyof AppSettingsJson,
    value: unknown,
  ) {
    if (
      value !== true ||
      (key !== "isVolumeTriggerEnabled" && key !== "showSmartSidebarHandle")
    ) {
      return;
    }
    let item = $permissionSnapshot?.items.find((entry) => entry.id === "accessibility");
    if (!item) {
      try {
        item = (await Native.getPermissionStatus(["accessibility"])).items[0];
      } catch {
        return;
      }
    }
    if (!item || item.granted) return;
    featurePrompt = {
      id: "accessibility",
      title:
        key === "isVolumeTriggerEnabled"
          ? "音量键触发需要无障碍服务"
          : "边缘把手需要无障碍服务",
      message:
        "仅监听音量键物理按键事件，不读取屏幕内容。未开启时该功能不会生效。",
    };
  }

  async function runFeaturePrompt() {
    const prompt = featurePrompt;
    featurePrompt = null;
    if (prompt) await openPermissionSettings(prompt.id);
  }

  async function startRecording() {
    if (isRecording) return;
    let mic = $permissionSnapshot?.items.find((item) => item.id === "microphone");
    if (!mic) {
      try {
        mic = (await Native.getPermissionStatus(["microphone"])).items[0];
      } catch {
        // 预检失败继续走桥；Native 会返回 mic_permission_denied。
      }
    }
    if (mic && !mic.granted) {
      if (mic.action === "request") {
        const result = await requestPermission("microphone");
        if (result?.result !== "granted") {
          partialText = "麦克风未授权";
          return;
        }
      } else {
        partialText = "麦克风未授权，请到设置中开启";
        return;
      }
    }
    isRecording = true;
    partialText = "";
    try {
      await Native.startVoiceCapture();
    } catch (e: any) {
      partialText = "Error: " + (e?.message || e);
      isRecording = false;
    }
  }

  async function stopRecording() {
    if (!isRecording) return;
    isRecording = false;
    await Native.stopVoiceCapture().catch(() => {});
  }

  function goBack() {
    navigate("#/home");
  }

  // 智能侧边栏布局重置（21 号 §3.4）：侧边 + 垂直位置回默认；宽高自适应，不再持久化。
  async function resetSidebarLayout() {
    try {
      settings = await Native.updateSettings({
        smartSidebarSide: "right",
        smartSidebarHandleYPct: 0.5,
      } as any);
    } catch (e: any) {
      console.error("resetSidebarLayout failed", e);
    }
  }
</script>

<div class="settings" data-testid="settings-page">
  <header class="top-bar">
    <button class="back-btn" on:click={goBack} aria-label="返回">←</button>
    <h1 class="title">设置</h1>
  </header>

  {#if loadError}
    <div class="error" role="alert">设置加载失败：{loadError}</div>
  {:else if !settings}
    <div class="loading">加载中…</div>
  {:else}
    <div class="body">
      <!-- 第一组：快捷触发 -->
      <section class="group">
        <h2 class="group-title">快捷触发</h2>

        <label class="row">
          <span class="row-label">音量键触发</span>
          <input
            type="checkbox"
            checked={settings.isVolumeTriggerEnabled}
            disabled={savingKey === "isVolumeTriggerEnabled"}
            on:change={(e) => patch("isVolumeTriggerEnabled", e.currentTarget.checked)}
          />
        </label>

        <label class="row">
          <span class="row-label">触发键位</span>
          <select
            value={settings.volumeTriggerKey}
            on:change={(e) => patch("volumeTriggerKey", e.currentTarget.value)}
          >
            <option value="volume_down">音量下键</option>
            <option value="volume_up">音量上键</option>
          </select>
        </label>

        <div class="row">
          <span class="row-label">长按阈值（T_trigger）</span>
          <span class="row-value">{settings.longPressThresholdMs}ms</span>
        </div>
        <input
          type="range"
          min={settings.thresholds.tTriggerMinMs}
          max={settings.thresholds.tTriggerMaxMs}
          step="10"
          value={settings.longPressThresholdMs}
          on:change={(e) => patch("longPressThresholdMs", Number(e.currentTarget.value))}
        />

        <div class="row">
          <span class="row-label">键盘模式阈值（T_kb）</span>
          <span class="row-value">{settings.volumeKeyKeyboardThresholdMs}ms</span>
        </div>
        <input
          type="range"
          min={settings.thresholds.tKbMinMs}
          max={settings.thresholds.tKbMaxMs}
          step="10"
          value={settings.volumeKeyKeyboardThresholdMs}
          on:change={(e) => patch("volumeKeyKeyboardThresholdMs", Number(e.currentTarget.value))}
        />

        <div class="row">
          <span class="row-label">锁定持续录音（T_latch，0=关）</span>
          <span class="row-value">{formatSeconds(settings.volumeHoldAutorecordArmMs)}s</span>
        </div>
        <input
          type="range"
          min={0}
          max={settings.thresholds.tLatchMaxMs / 1000}
          step="0.1"
          value={settings.volumeHoldAutorecordArmMs / 1000}
          on:change={(e) => patch("volumeHoldAutorecordArmMs", Math.round(Number(e.currentTarget.value) * 1000))}
        />

        <label class="row">
          <span class="row-label">边缘把手</span>
          <input
            type="checkbox"
            checked={settings.showSmartSidebarHandle}
            disabled={savingKey === "showSmartSidebarHandle"}
            on:change={(e) => patch("showSmartSidebarHandle", e.currentTarget.checked)}
          />
        </label>

        <!-- 智能侧边栏布局（21 号 §3.4 v2）：侧边 + 把手垂直位；面板宽高自适应。 -->
        {#if settings.showSmartSidebarHandle}
          <div class="row">
            <span class="row-label">侧边栏侧</span>
            <span class="seg">
              <button class:seg-on={settings.smartSidebarSide === "right"} aria-pressed={settings.smartSidebarSide === "right"} on:click={() => patch("smartSidebarSide", "right")}>右侧</button>
              <button class:seg-on={settings.smartSidebarSide === "left"} aria-pressed={settings.smartSidebarSide === "left"} on:click={() => patch("smartSidebarSide", "left")}>左侧</button>
            </span>
          </div>
          <div class="row">
            <span class="row-label">把手位置（垂直）</span>
            <span class="row-value">{Math.round(settings.smartSidebarHandleYPct * 100)}%</span>
          </div>
          <input
            type="range"
            min="8"
            max="92"
            step="1"
            value={Math.round(settings.smartSidebarHandleYPct * 100)}
            aria-label="把手位置"
            on:change={(e) => patch("smartSidebarHandleYPct", Number(e.currentTarget.value) / 100)}
          />
          <div class="row">
            <button class="sidebar-reset-btn" on:click={resetSidebarLayout}>重置把手布局</button>
          </div>
          <p class="hint">把手可垂直拖动定位、长按重置；面板宽高与四边留白自适应，无需设置。把手依赖系统无障碍服务，状态见下方「权限」组。</p>
        {/if}

        <label class="row">
          <span class="row-label">自动清理无引用图片</span>
          <input
            type="checkbox"
            checked={settings.autoCleanupImages}
            disabled={savingKey === "autoCleanupImages"}
            on:change={(e) => patch("autoCleanupImages", e.currentTarget.checked)}
          />
        </label>
      </section>

      <!-- 第二组：权限（08 号 §4 / 06 号计划 B2） -->
      <PermissionGroup
        snapshot={$permissionSnapshot}
        loading={$permissionLoading}
        error={$permissionError}
        busyId={permissionBusyId}
        onAction={handlePermissionAction}
        onRefresh={() => void refreshPermissions()}
      />

      <!-- 第三组：语音识别 -->
      <section class="group">
        <h2 class="group-title">语音识别</h2>
        <div class="row">
          <span class="row-label">模型状态</span>
          <span class="row-value">{isModelInstalled ? "已安装" : "未安装"}</span>
        </div>
        <div class="voice-test">
          <button class="voice-btn" on:click={isRecording ? stopRecording : startRecording}>
            {isRecording ? "停止" : "开始语音测试"}
          </button>
          {#if isRecording}
            <div class="level-bar" style={`width:${Math.min(100, Math.round(voiceLevel * 100))}%`}></div>
          {/if}
          {#if partialText}
            <p class="partial">{partialText}</p>
          {/if}
        </div>
        <p class="hint">模型管理下载页随语音会话重构（A2）一起提供。</p>
      </section>

      <!-- 第三组：同步（已删模块留空位） -->
      <section class="group">
        <h2 class="group-title">同步</h2>
        <p class="hint">同步功能已移除（09 号）；接口位保留，重新立项时回填。</p>
      </section>

      <!-- 第四组：外观（S6 / D-05 基建消费端：glassAlpha 单源 → 全玻璃面热生效 R-07） -->
      <section class="group">
        <h2 class="group-title">外观</h2>

        <div class="row">
          <span class="row-label">玻璃透明度（全局实时）</span>
          <span class="row-value">{Math.round(settings.glassAlpha * 100)}%</span>
        </div>
        <input
          type="range"
          min={settings.glassAlphaMin}
          max={settings.glassAlphaMax}
          step="0.01"
          value={settings.glassAlpha}
          aria-label="玻璃透明度"
          on:input={(e) => applyGlassAlpha(Number(e.currentTarget.value))}
          on:change={(e) => patch("glassAlpha", Number(e.currentTarget.value))}
        />
        <div class="glass-preview">玻璃面预览 · 文字恒 100%</div>

        <div class="row">
          <span class="row-label">主题</span>
          <span class="seg">
            <button class:seg-on={settings.theme === "auto"} aria-pressed={settings.theme === "auto"} on:click={() => patch("theme", "auto")}>跟随系统</button>
            <button class:seg-on={settings.theme === "light"} aria-pressed={settings.theme === "light"} on:click={() => patch("theme", "light")}>浅色</button>
            <button class:seg-on={settings.theme === "dark"} aria-pressed={settings.theme === "dark"} on:click={() => patch("theme", "dark")}>深色</button>
          </span>
        </div>

        <div class="row">
          <span class="row-label">默认胶囊类型</span>
        </div>
        <div class="type-row" role="group" aria-label="默认胶囊类型">
          {#each CAPSULE_TYPES.filter((t) => t.value !== "ALL") as t (t.value)}
            <button
              class="type-chip"
              class:chip-on={settings.defaultCapsuleType === t.value}
              style={`--c:${t.colorVar}`}
              aria-pressed={settings.defaultCapsuleType === t.value}
              on:click={() => patch("defaultCapsuleType", t.value)}
            >
              <span class="dot" aria-hidden="true"></span>{t.label}
            </button>
          {/each}
        </div>
      </section>

      <!-- 调试组：仅 Debug 构建可见；单组件调试页入口（vditor/媒体/事件日志） -->
      {#if debuggable}
        <section class="group">
          <h2 class="group-title">调试</h2>
          <button class="debug-entry" on:click={() => navigate("#/debug/editor")}>
            <span class="row-label">Vditor 组件调试</span>
            <span class="row-value">打开 →</span>
          </button>
          <p class="hint">单组件调试：编辑、相册/拍照、惰性草稿、事件日志；仅 Debug 构建显示。</p>
        </section>
      {/if}

      <PermissionPrompt
        open={featurePrompt !== null}
        title={featurePrompt?.title ?? ""}
        message={featurePrompt?.message ?? ""}
        actionLabel="去开启"
        onAction={runFeaturePrompt}
        onDismiss={() => (featurePrompt = null)}
      />
    </div>
  {/if}
</div>

<style>
  .settings {
    display: flex;
    flex-direction: column;
    height: 100%;
    background: var(--md-canvas);
    overflow-y: auto;
  }
  .top-bar {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 16px;
    padding-top: max(16px, env(safe-area-inset-top));
    background: var(--md-top-bar-bg);
    color: var(--md-top-bar-fg);
    position: sticky;
    top: 0;
  }
  .back-btn {
    background: none;
    border: none;
    color: var(--md-top-bar-fg);
    font-size: 20px;
    cursor: pointer;
  }
  .title { font-size: 18px; font-weight: 600; }
  .body { padding: 8px 16px 32px; }
  .group {
    margin-bottom: 16px;
    background: var(--md-paper);
    border-radius: 12px;
    padding: 12px 16px;
  }
  .group-title {
    font-size: 13px;
    font-weight: 700;
    color: var(--md-secondary);
    text-transform: uppercase;
    letter-spacing: 0.5px;
    margin-bottom: 8px;
  }
  .row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 8px 0;
    font-size: 14px;
    color: var(--md-primary);
  }
  .row-value { color: var(--md-secondary); font-size: 13px; }
  input[type="range"] { width: 100%; margin-bottom: 8px; }
  .hint { font-size: 12px; color: var(--md-secondary); margin: 4px 0 8px; }
  .voice-test { padding: 8px 0; }
  .voice-btn {
    padding: 8px 16px;
    border: none;
    border-radius: 8px;
    background: var(--md-accent);
    color: var(--md-top-bar-fg);
    font-size: 14px;
    cursor: pointer;
  }
  .sidebar-reset-btn {
    padding: 7px 14px;
    border: 1px solid var(--md-divider-strong);
    border-radius: 999px;
    background: none;
    color: var(--md-fg2);
    font-size: 12px;
    cursor: pointer;
    min-height: 36px;
  }
  .sidebar-reset-btn:active {
    background: var(--md-divider);
  }
  .debug-entry {
    display: flex;
    align-items: center;
    justify-content: space-between;
    width: 100%;
    min-height: var(--md-touch-min);
    padding: 8px 0;
    border: none;
    background: none;
    color: var(--md-primary);
    font-size: 14px;
    cursor: pointer;
    text-align: left;
  }
  .debug-entry:active { opacity: 0.7; }
  .level-bar {
    height: 4px;
    background: var(--md-accent);
    border-radius: 2px;
    margin-top: 8px;
    transition: width 80ms linear;
  }
  .partial { font-size: 13px; color: var(--md-primary); margin-top: 8px; }
  .glass-preview {
    border-radius: 12px;
    padding: 10px 12px;
    font-size: 12.5px;
    color: var(--md-fg);
    border: 1px solid var(--md-glass-stroke, var(--md-divider));
    background: rgb(var(--md-glass-tint-rgb, 250, 250, 252) / var(--md-glass-alpha, 0.78));
    backdrop-filter: blur(18px) saturate(1.4);
    -webkit-backdrop-filter: blur(18px) saturate(1.4);
    margin-bottom: 10px;
  }
  .seg { display: inline-flex; border: 1px solid var(--md-divider-strong); border-radius: 999px; overflow: hidden; }
  .seg button { border: none; background: none; color: var(--md-fg2); font-size: 12px; padding: 7px 12px; cursor: pointer; min-height: 36px; }
  .seg button.seg-on { background: var(--md-accent); color: #fff; }
  .type-row { display: flex; gap: 8px; flex-wrap: wrap; padding: 4px 0 8px; }
  .type-chip {
    display: inline-flex; align-items: center; gap: 6px; min-height: 44px; padding: 0 14px;
    border-radius: 999px; border: 1px solid var(--md-divider-strong); background: var(--md-surface);
    color: var(--md-fg); font-size: 13px; cursor: pointer;
  }
  .type-chip .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--c); }
  .type-chip.chip-on { border-color: var(--c); box-shadow: inset 0 0 0 1px var(--c); font-weight: 600; }
  .loading { padding: 24px; text-align: center; color: var(--md-secondary); }
  .error { padding: 16px; color: #b3261e; font-size: 14px; }
</style>
