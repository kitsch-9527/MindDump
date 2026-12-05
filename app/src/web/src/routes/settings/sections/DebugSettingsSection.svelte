<script lang="ts">
  import "../settings-shared.css";
  import { navigate } from "../../../stores/routeStore";
  import { Native } from "../../../bridge/native";
  import { toast } from "../../../lib/toast";

  /** 音量键语音链路触发：以音量键会话完全相同的 intent 启动悬浮录入宿主。
   *  背景：ColorOS 在系统层消费 adb 注入的音量键，无障碍 key filter 收不到，
   *  物理长按之外这是唯一的人工链路验证手段。桥侧仅 Debug 构建放行。 */
  async function triggerVoiceHost() {
    try {
      const res = await Native.debugStartVoiceCaptureHost();
      toast(`音量键语音宿主已触发（traceId=${res?.traceId ?? "?"}）`);
    } catch (err: any) {
      toast("触发失败：" + String(err?.message || err));
    }
  }
</script>

<!-- 调试子页：仅 Debug 构建可达（导航入口由 SettingsHome 按 debuggable 渲染）；
     直接深链 #/settings/debug 的非 Debug 构建落到壳层兜底（未知路由 → 首页）。 -->
<div class="set-groups">
  <section class="set-group">
    <button class="set-entry" on:click={triggerVoiceHost}>
      <span>音量键语音链路触发</span>
      <span class="set-row-value">触发 →</span>
    </button>
    <p class="set-hint">
      以音量键会话同款 intent 启动悬浮录入卡（语音模式）：验证宿主开录 → 编辑框流式出字 →
      松手定稿 → 保存落库全链路，无需物理长按音量键。仅 Debug 构建可用。
    </p>
  </section>
  <section class="set-group">
    <button class="set-entry" on:click={() => navigate("#/debug/editor")}>
      <span>Vditor 组件调试</span>
      <span class="set-row-value">打开 →</span>
    </button>
    <p class="set-hint">单组件调试：编辑、相册/拍照、惰性草稿、事件日志；仅 Debug 构建显示。</p>
  </section>
</div>
