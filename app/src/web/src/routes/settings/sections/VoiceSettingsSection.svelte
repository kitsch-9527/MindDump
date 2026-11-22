<script lang="ts">
  import { onMount } from "svelte";
  import { onDestroy } from "svelte";
  import "../settings-shared.css";
  import { Native } from "../../../bridge/native";
  import { refreshVoiceModel, voiceModelInstalled } from "../../../stores/settingsStore";
  import {
    openPermissionSettings,
    permissionSnapshot,
    refreshPermissions,
    requestPermission,
  } from "../../../stores/permissionStore";

  // 语音测试（原单页保留；P-ST-4 统一走 v2 桥）
  let isRecording = false;
  let partialText = "";
  let voiceLevel = 0;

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
    void refreshVoiceModel();
    void refreshPermissions(["microphone"]);
  });

  // R2 防残留（09 号计划 §9）：离开语音子页（组件随子路由销毁）必须停录。
  onDestroy(() => {
    unsubs.forEach((u) => u());
    if (isRecording) {
      isRecording = false;
      void Native.stopVoiceCapture().catch(() => {});
    }
  });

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
        void openPermissionSettings("microphone").catch(() => {});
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
</script>

<div class="set-groups">
    <section class="set-group">
      <h2 class="set-group-title">模型</h2>
      <div class="set-row">
        <span>模型状态</span>
        <span class="set-row-value">{$voiceModelInstalled ? "已安装" : "未安装"}</span>
      </div>
    </section>

    <section class="set-group">
      <h2 class="set-group-title">引擎测试</h2>
      <div class="set-voice-test">
        <button class="set-voice-btn" on:click={isRecording ? stopRecording : startRecording}>
          {isRecording ? "停止" : "开始语音测试"}
        </button>
        {#if isRecording}
          <div class="set-level-bar" style={`width:${Math.min(100, Math.round(voiceLevel * 100))}%`}></div>
        {/if}
        {#if partialText}
          <p class="set-partial">{partialText}</p>
        {/if}
      </div>
    </section>

    <p class="set-hint">模型管理下载页随语音会话重构（A2）一起提供。</p>
  </div>
