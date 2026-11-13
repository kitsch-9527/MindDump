<script lang="ts">
  import { onMount } from "svelte";
  import { Native, type AppSettingsJson } from "../bridge/native";
  import { navigate } from "../stores/routeStore";

  // ── α3 设置通道（08 号 §6.2 双方法 JSON 通道；11 号 C 团队填充完整 UI） ────────
  let settings: AppSettingsJson | null = null;
  let loadError: string | null = null;
  let savingKey: string | null = null;

  // 语音测试（原 Web 语音测试保留；P-ST-4 统一走 v2 桥）
  let isRecording = false;
  let partialText = "";
  let voiceLevel = 0;
  let isModelInstalled = false;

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
      try {
        settings = await Native.getSettings();
      } catch (e: any) {
        loadError = String(e?.message || e);
      }
    })();
    return () => unsubs.forEach((u) => u());
  });

  async function patch(key: keyof AppSettingsJson, value: unknown) {
    savingKey = String(key);
    try {
      settings = await Native.updateSettings({ [key]: value } as any);
    } catch (e: any) {
      console.error("updateSettings failed", e);
    } finally {
      savingKey = null;
    }
  }

  async function startRecording() {
    if (isRecording) return;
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
</script>

<div class="settings" data-testid="settings-page">
  <header class="top-bar">
    <button class="back-btn" on:click={goBack} aria-label="Back">←</button>
    <h1 class="title">Settings</h1>
  </header>

  {#if loadError}
    <div class="error" role="alert">设置加载失败：{loadError}</div>
  {:else if !settings}
    <div class="loading">Loading…</div>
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
          <span class="row-value">{settings.volumeHoldAutorecordArmMs}ms</span>
        </div>
        <input
          type="range"
          min={0}
          max={settings.thresholds.tLatchMaxMs}
          step={50}
          value={settings.volumeHoldAutorecordArmMs}
          on:change={(e) => patch("volumeHoldAutorecordArmMs", Number(e.currentTarget.value))}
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

      <!-- 第二组：语音识别 -->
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

      <!-- 第四组：通用 -->
      <section class="group">
        <h2 class="group-title">通用</h2>
        <p class="hint">主题 / 默认类型（预留）。</p>
      </section>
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
  .level-bar {
    height: 4px;
    background: var(--md-accent);
    border-radius: 2px;
    margin-top: 8px;
    transition: width 80ms linear;
  }
  .partial { font-size: 13px; color: var(--md-primary); margin-top: 8px; }
  .loading { padding: 24px; text-align: center; color: var(--md-secondary); }
  .error { padding: 16px; color: #b3261e; font-size: 14px; }
</style>
