<script lang="ts">
  import "../settings-shared.css";
  import { navigate } from "../../../stores/routeStore";
</script>

<!-- 调试子页：仅 Debug 构建可达（导航入口由 SettingsHome 按 debuggable 渲染）；
     直接深链 #/settings/debug 的非 Debug 构建落到壳层兜底（未知路由 → 首页）。 -->
<div class="set-groups">
  <section class="set-group">
    <button class="set-entry" on:click={() => navigate("#/debug/editor")}>
      <span>Vditor 组件调试</span>
      <span class="set-row-value">打开 →</span>
    </button>
    <p class="set-hint">单组件调试：编辑、相册/拍照、惰性草稿、事件日志；仅 Debug 构建显示。</p>
  </section>
</div>
