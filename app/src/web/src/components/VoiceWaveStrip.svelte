<script lang="ts">
  import { onDestroy, onMount } from "svelte";
  import {
    Native,
    type VoicePlaybackEventJson,
  } from "../bridge/native";
  import {
    cancelGesture,
    gestureDown,
    gestureMove,
    gestureUp,
    isLongPressDue,
    LONG_PRESS_MS,
    markLongPressFired,
    type GestureState,
  } from "../lib/voiceWave";
  import { toast } from "../lib/toast";

  /**
   * 录音波形条（ui/编辑页录音波形条-生成逻辑与交互设计.html §3）：
   * 编辑页滚动流最末的单行组件——预渲染波形 + 三手势（点按播放 / 横拖 seek /
   * 长按交系统应用打开）。播放态由原生 `voicePlayback` 事件驱动（200ms 节流，
   * 按 capsuleId 归属）；波形数据来自 `getVoiceWaveform`（sidecar 直读或懒算）。
   */

  export let capsuleId: string;
  export let voiceRecordingPath: string;

  // ── 波形数据（§3.1 进入动作：loadCapsule 感知录音后并行取 peaks）──────────
  let peaks: number[] | null = null; // null = 加载中（骨架 shimmer）
  let durMs = 0;
  let fileMissing = false; // error 空态：灰钮 + 文案，两路手势关闭

  // ── 播放态（voicePlayback 事件驱动；扫动期间以本地预览为准 §3.3）──────────
  let playing = false;
  let paused = false;
  let positionMs = 0;
  let scrubbing = false;
  let scrubPosMs = 0;
  let bubbleLeftPct = 0;

  // ── 手势状态机（判定在 lib/voiceWave 纯函数，vitest 锁边界）────────────────
  let gesture: GestureState | null = null;
  let longTimer: ReturnType<typeof setTimeout> | null = null;
  let lastSeekSentAt = 0;
  let waveEl: HTMLDivElement;

  $: totalSec = Math.max(1, Math.round(durMs / 1000));
  $: displayMs = scrubbing ? scrubPosMs : positionMs;
  $: frac = durMs > 0 ? Math.min(1, Math.max(0, displayMs / durMs)) : 0;
  $: clipStyle = `inset(0 ${(100 - frac * 100).toFixed(2)}% 0 0)`;
  $: cursorStyle = `${(frac * 100).toFixed(2)}%`;
  $: clockText =
    playing || paused || scrubbing
      ? `${fmt(displayMs / 1000)} / ${fmt(totalSec)}`
      : `${totalSec}″`;

  function fmt(sec: number): string {
    const s = Math.max(0, Math.floor(sec));
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
  }

  // ── 进入：取波形 + 订阅播放事件 + 首次教练提示（§3.1）──────────────────────
  const offPlayback = Native.on("voicePlayback", (e: VoicePlaybackEventJson) => {
    if (!e || e.capsuleId !== capsuleId) return;
    if (e.state === "error") {
      fileMissing = true;
      playing = false;
      paused = false;
      return;
    }
    playing = e.state === "playing";
    paused = e.state === "paused";
    if (e.state === "idle") {
      // 播放完成自动回 idle：游标隐藏、进度归零（§3.3）
      positionMs = 0;
    } else if (!scrubbing) {
      positionMs = e.positionMs;
    }
  });

  onMount(async () => {
    try {
      const r = await Native.getVoiceWaveform(capsuleId);
      if (r && r.ok) {
        peaks = r.peaks;
        durMs = r.durMs;
      } else {
        fileMissing = true;
      }
    } catch {
      fileMissing = true;
    }
    showCoachOnce();
  });

  // 首次教练提示：一次性（localStorage 记位），3.5s 或首次交互后淡出
  let coachShown = false;
  function showCoachOnce() {
    try {
      if (localStorage.getItem("md.voice.coach.seen") === "1") return;
    } catch {
      /* 无存储环境（调试浏览器隐私模式）忽略 */
    }
    coachShown = true;
    setTimeout(() => (coachShown = false), 3500);
  }

  function dismissCoach() {
    if (!coachShown) return;
    coachShown = false;
    try {
      localStorage.setItem("md.voice.coach.seen", "1");
    } catch {
      /* 忽略 */
    }
  }

  // ── 三手势接线（§3.2）─────────────────────────────────────────────────────
  function onPointerDown(e: PointerEvent) {
    if (fileMissing || !peaks) return;
    dismissCoach();
    // 防异常指针序（capture 对无效 pointerId 会抛）
    try {
      (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
    } catch {
      /* 忽略 */
    }
    gesture = gestureDown(e.clientX, e.clientY, performance.now());
    scheduleLongPress();
  }

  function scheduleLongPress() {
    clearLongTimer();
    longTimer = setTimeout(() => {
      if (gesture && isLongPressDue(gesture, performance.now())) {
        markLongPressFired(gesture);
        void openExternally(); // 触觉 + 系统 chooser（原生侧 §3.4）
      }
    }, LONG_PRESS_MS);
  }

  function onPointerMove(e: PointerEvent) {
    if (!gesture) return;
    const verdict = gestureMove(gesture, e.clientX, e.clientY);
    if (verdict === "scrub") {
      clearLongTimer();
      scrubbing = true;
      const rect = waveEl.getBoundingClientRect();
      const f = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
      scrubPosMs = f * durMs;
      bubbleLeftPct = f * 100;
      // 扫动 seek 节流 250ms（§3.2）；抬起再提交一次
      const now = performance.now();
      if (now - lastSeekSentAt > 250) {
        lastSeekSentAt = now;
        void Native.seekVoice(Math.round(scrubPosMs));
      }
    } else if (verdict === "cancel") {
      clearLongTimer();
      gesture = null;
    }
  }

  function onPointerUp() {
    clearLongTimer();
    if (!gesture) return;
    const verdict = gestureUp(gesture, performance.now());
    gesture = null;
    if (verdict === "tap") {
      // 整条命中（§3.2）：播放/暂停 toggle（paused → playVoice 由控制器续播）
      if (playing) void Native.pauseVoice();
      else void Native.playVoice(capsuleId);
    } else if (verdict === "scrub-commit") {
      scrubbing = false;
      positionMs = scrubPosMs;
      void Native.seekVoice(Math.round(scrubPosMs));
    }
    // long-press：openExternally 已在定时器触发，抬起不回退（§3.2）
  }

  function onPointerCancel() {
    clearLongTimer();
    if (gesture) cancelGesture(gesture);
    gesture = null;
    scrubbing = false;
  }

  function clearLongTimer() {
    if (longTimer) {
      clearTimeout(longTimer);
      longTimer = null;
    }
  }

  async function openExternally() {
    try {
      const r = await Native.openVoiceExternally(capsuleId);
      if (!r || !r.ok) {
        toast(r?.reason === "no_handler" ? "没有可用的音频应用" : "录音文件不存在");
      }
    } catch {
      toast("打开失败");
    }
  }

  // ── 键盘可达（role=slider）：Space/Enter 播放暂停，←/→ 快进退 5s ───────────
  function onKeyDown(e: KeyboardEvent) {
    if (fileMissing || !peaks) return;
    if (e.key === " " || e.key === "Enter") {
      e.preventDefault();
      if (playing) void Native.pauseVoice();
      else void Native.playVoice(capsuleId);
    } else if (e.key === "ArrowLeft" || e.key === "ArrowRight") {
      e.preventDefault();
      const target = Math.min(durMs, Math.max(0, positionMs + (e.key === "ArrowRight" ? 5000 : -5000)));
      positionMs = target;
      void Native.seekVoice(Math.round(target));
    }
  }

  onDestroy(() => {
    offPlayback();
    clearLongTimer();
  });
</script>

<div class="coach-wrap">
  {#if coachShown}
    <div class="coach">点按播放 · 长按交给其他应用</div>
  {/if}
  <div
    class="voice-strip"
    class:playing
    class:scrubbing
    class:error={fileMissing}
    role="slider"
    tabindex={fileMissing ? -1 : 0}
    aria-label={`录音 ${totalSec} 秒，点按播放，长按用其他应用打开`}
    aria-valuemin={0}
    aria-valuemax={Math.round(durMs)}
    aria-valuenow={Math.round(frac * durMs)}
    on:pointerdown={onPointerDown}
    on:pointermove={onPointerMove}
    on:pointerup={onPointerUp}
    on:pointercancel={onPointerCancel}
    on:contextmenu|preventDefault
    on:keydown={onKeyDown}
  >
    <span class="vs-play" aria-hidden="true">
      {#if playing}
        <svg viewBox="0 0 24 24"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z" /></svg>
      {:else}
        <svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z" /></svg>
      {/if}
    </span>
    {#if fileMissing}
      <span class="vs-errtext">录音文件不存在（可能已被清理）</span>
    {:else if peaks === null}
      <div class="vs-wave" aria-hidden="true">
        <div class="vs-skeleton">
          {#each Array(14) as _}<i />{/each}
        </div>
      </div>
      <span class="vs-dur">…</span>
    {:else}
      <div class="vs-wave" bind:this={waveEl} aria-hidden="true">
        <div class="vs-layer bottom">
          {#each peaks as p}<i style={`--pk:${p}`} />{/each}
        </div>
        <div class="vs-layer top" style:clip-path={clipStyle}>
          {#each peaks as p}<i style={`--pk:${p}`} />{/each}
        </div>
        {#if playing || scrubbing}
          <div class="vs-cursor" style:left={cursorStyle} />
        {/if}
        {#if scrubbing}
          <div class="vs-bubble" style:left={`${bubbleLeftPct.toFixed(1)}%`}>{fmt(scrubPosMs / 1000)}</div>
        {/if}
      </div>
      <span class="vs-dur">{clockText}</span>
    {/if}
  </div>
</div>

<style>
  .coach-wrap {
    position: relative;
  }
  /* 首次教练提示（一次性）：条上方胶囊，3.5s 或首次交互后淡出 */
  .coach {
    position: absolute;
    bottom: calc(100% + 6px);
    left: 50%;
    transform: translateX(-50%);
    z-index: 6;
    background: var(--md-fg);
    color: var(--md-canvas);
    font-size: 11.5px;
    font-weight: 500;
    padding: 6px 14px;
    border-radius: var(--md-r-pill);
    white-space: nowrap;
    pointer-events: none;
    box-shadow: 0 4px 16px rgba(0, 0, 0, 0.18);
    animation: coach-in 240ms var(--md-ease-standard, ease);
  }
  @keyframes coach-in {
    from {
      opacity: 0;
      transform: translateX(-50%) translateY(4px);
    }
    to {
      opacity: 1;
      transform: translateX(-50%) translateY(0);
    }
  }
  @media (prefers-reduced-motion: reduce) {
    .coach {
      animation: none;
    }
  }

  /* 白卡几何（08 号 T2.4）：radius 16 / margin 12；滚动流最末，底部留 14px */
  .voice-strip {
    display: flex;
    align-items: center;
    gap: 10px;
    background: var(--md-surface);
    border-radius: var(--md-r-card);
    margin: 2px 12px 14px;
    padding: 10px 12px;
    min-height: 56px;
    user-select: none;
    -webkit-user-select: none;
    touch-action: pan-y; /* 纵向滚动让位页面（§3.2 滚动逃逸） */
    outline: none;
  }
  .voice-strip:focus-visible {
    box-shadow: 0 0 0 2px color-mix(in srgb, var(--md-accent) 55%, transparent);
  }

  .vs-play {
    flex: none;
    width: 36px;
    height: 36px;
    border-radius: 50%;
    display: grid;
    place-items: center;
    background: color-mix(in srgb, var(--md-accent) 12%, transparent);
    color: var(--md-accent);
    transition: background 160ms var(--md-ease-standard, ease);
  }
  .vs-play svg {
    width: 16px;
    height: 16px;
    fill: currentColor;
  }
  .voice-strip.playing .vs-play {
    background: var(--md-accent);
    color: #fff;
  }
  .voice-strip.error .vs-play {
    background: var(--md-divider);
    color: var(--md-fg3);
  }

  .vs-wave {
    position: relative;
    flex: 1;
    height: 40px;
    min-width: 0;
  }
  .vs-layer {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    gap: 1.5px;
    pointer-events: none;
  }
  .vs-layer i {
    flex: 1;
    height: calc(var(--pk) * 100%);
    min-height: 2px;
    border-radius: 2px;
    background: color-mix(in srgb, var(--md-fg) 18%, transparent);
  }
  .vs-layer.top i {
    background: var(--md-accent);
  }
  .vs-cursor {
    position: absolute;
    top: -2px;
    bottom: -2px;
    width: 2px;
    border-radius: 1px;
    background: var(--md-accent);
    transform: translateX(-1px);
  }
  @media (prefers-reduced-motion: reduce) {
    .vs-cursor {
      transition: none;
    }
  }

  /* 扫动时间气泡（黑底白字 tabular-nums，跟随指针 §3.2） */
  .vs-bubble {
    position: absolute;
    bottom: calc(100% + 6px);
    transform: translateX(-50%);
    background: var(--md-fg);
    color: var(--md-canvas);
    font-size: 11px;
    font-weight: 600;
    font-variant-numeric: tabular-nums;
    padding: 3px 9px;
    border-radius: 8px;
    white-space: nowrap;
    pointer-events: none;
  }

  /* peaks 未到前骨架 shimmer（复用编辑页加载语言） */
  .vs-skeleton {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    gap: 6px;
  }
  .vs-skeleton i {
    flex: 1;
    height: 12px;
    border-radius: 6px;
    background: linear-gradient(
      100deg,
      var(--md-divider) 30%,
      color-mix(in srgb, var(--md-fg) 6%, var(--md-divider)) 50%,
      var(--md-divider) 70%
    );
    background-size: 200% 100%;
    animation: vs-shimmer 1.2s linear infinite;
  }
  @keyframes vs-shimmer {
    from {
      background-position: 200% 0;
    }
    to {
      background-position: -200% 0;
    }
  }
  @media (prefers-reduced-motion: reduce) {
    .vs-skeleton i {
      animation: none;
    }
  }

  .vs-dur {
    flex: none;
    min-width: 44px;
    text-align: right;
    font-size: 11px;
    font-variant-numeric: tabular-nums;
    color: var(--md-fg3);
  }

  .vs-errtext {
    flex: 1;
    font-size: 12px;
    color: var(--md-fg3);
  }
</style>
