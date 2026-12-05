<script lang="ts">
  import { onMount, onDestroy } from "svelte";
  import { fade } from "svelte/transition";
  import { Native } from "../bridge/native";
  import SiyuanEditor from "../components/SiyuanEditor.svelte";
  import SystemHealthBanner from "../components/SystemHealthBanner.svelte";
  import { routeState, navigate } from "../stores/routeStore";
  import { lastVoiceFinal, type VoiceFinalPayload } from "../stores/voiceCaptureStore";
  import { toast } from "../lib/toast";
  import { VoiceDraftTracker } from "../lib/voiceDraft";

  // β1：保活挂载 —— source/traceId/mode 来自顶层 trigger 事件写入的路由参数
  $: source = $routeState.params.get("source") || "home";
  $: mode = $routeState.params.get("mode") || "keyboard";
  // host=1：由悬浮宿主（CaptureHostActivity）承载 → 保存/返回请求关窗，而非回应用内 Home
  $: isHostCapture = $routeState.params.get("host") === "1";

  // S5（D-12）：键盘泡 = vditor 通用编辑器（与 #/editor 同一组件）
  let capsuleTypeValue: string = "BLUE";
  let editorRef: SiyuanEditor;
  let saving = false;

  // IME 自适应（08 号 T1.9 / A3「操作行贴底」）：adjustResize 下 100vh 链路不缩，
  // 用 visualViewport 精确可视高度直接驱动卡片高度，IME 弹出时操作行始终贴键盘上缘。
  let visibleH = "";
  onMount(() => {
    const vv = window.visualViewport;
    if (!vv) return;
    const apply = () => {
      visibleH = `${Math.round(vv.height)}px`;
    };
    apply();
    vv.addEventListener("resize", apply);
    return () => vv.removeEventListener("resize", apply);
  });

  /** 类型相关 placeholder（08 号 T1.9）：五色语义各一句话。 */
  function placeholderFor(type: string): string {
    switch (type) {
      case "ORANGE":
        return "「- [ ] 」开头直接记待办";
      case "YELLOW":
        return "捕捉一个灵感…";
      case "GREEN":
        return "记会议要点…";
      case "RED":
        return "记一件重要的事…";
      default:
        return "随手记一条…";
    }
  }
  $: placeholderText = placeholderFor(capsuleTypeValue);

  // 音量键语音：Native 在 Activity onStart 提前开录，SPA 只做状态/文本落地。
  let voiceRecording = false;
  let voiceStarting = false;
  let voiceLatched = false;
  let voicePartial = "";
  let voiceLevel = 0;
  let pendingVoiceStop = false;
  // S4 产物标注：本次录入有语音贡献 → inputMethod=mixed（旧链路语义），桥随保存补挂 WAV。
  let voiceContributed = false;
  /** 已消费的 voiceFinal traceId（""=尚未消费）：避免事件流与 getVoiceCaptureState 兜底双插。 */
  let lastConsumedFinalTrace: string = "";
  // 语音流式暂存段跟踪（一期）：partial 全量快照 replace 暂存段、final 权威覆盖；
  // 纯逻辑收口在 lib/voiceDraft（可单测），这里只做事件接线。
  const voiceDraft = new VoiceDraftTracker(() => editorRef);

  // 保活路由：每次进入 #/capture（含音量键/磁贴重复触发）清空上一会话残留，避免串内容。
  // 判定用「路由边沿」而非 key 相等：首页→录入的 route 参数与上次完全相同也要重置。
  let prevRoute = "";
  let prevTrace = "";
  $: {
    const route = $routeState.route;
    const trace = $routeState.params.get("traceId") || "";
    const nowOnCapture = route === "/capture";
    const wasOnCapture = prevRoute === "/capture";
    if (nowOnCapture && (!wasOnCapture || (trace !== "" && trace !== prevTrace))) {
      void resetForNewCapture(wasOnCapture);
    } else if (!nowOnCapture && wasOnCapture) {
      // 离开录入页：停止仍在进行的语音，避免后台录音
      stopVoiceCapture(true);
    }
    prevRoute = route;
    prevTrace = trace;
  }

  async function resetForNewCapture(stopExistingVoice: boolean) {
    const currentMode = $routeState.params.get("mode") || "keyboard";
    if (stopExistingVoice) {
      stopVoiceCapture(true);
      // 等旧会话 stopRecording 完成，避免新会话启动撞上旧的 finalize
      await new Promise((r) => setTimeout(r, 250));
    }
    voiceRecording = false;
    voiceStarting = false;
    voiceLatched = false;
    voicePartial = "";
    voiceLevel = 0;
    pendingVoiceStop = false;
    voiceContributed = false;
    lastConsumedFinalTrace = "";
    // 新会话：语音暂存锚点作废重锚（stopVoiceCapture 刻意不 clear —— 停录后 final 仍需 replace 暂存段）
    voiceDraft.clear();
    draftId = null;
    draftBaseContent = null;
    draftCreatedForAttach = false;
    editorRef?.resetMediaSession();
    editorRef?.setMarkdown("");
    try {
      const s = await Native.getSettings();
      capsuleTypeValue = s.defaultCapsuleType || "BLUE";
    } catch {
      capsuleTypeValue = "BLUE";
    }
    if (currentMode === "voice") {
      void startVoiceCapture();
    }
  }

  // 插图（06 §媒体 / D-09）：组件负责选图/入库/内联；本页只负责首次插图前落草稿。
  let draftId: string | null = null;
  let draftCreatedForAttach = false;
  /** 草稿创建时写下的正文：之后保存到这条草稿的基线（25 号 X6）。 */
  let draftBaseContent: string | null = null;

  function currentMarkdown(): string {
    return (editorRef?.getMarkdown() || "").trim();
  }

  /** SiyuanEditor 选图前回调：没有草稿胶囊时先创建一个（图片需要宿主 id）。 */
  async function ensureMediaHost(): Promise<string | null> {
    if (draftId) return draftId;
    const content = currentMarkdown();
    try {
      const res = await Native.saveCapsule({
        // 图片-only 胶囊：用占位正文落草稿（与分享入库的图片占位语义一致）
        content: content || "图片",
        capsuleType: capsuleTypeValue,
        source: source || "home",
        inputMethod: voiceContributed ? "mixed" : "manual",
      } as any);
      draftId = (res as any)?.id ?? null;
      draftBaseContent = draftId ? content || "图片" : null;
      draftCreatedForAttach = !!draftId && content.length === 0;
      return draftId;
    } catch (err: any) {
      toast("插图失败：" + String(err?.message || err));
      return null;
    }
  }

  /** 用户取消选图：回收为插图临时创建且仍为空的草稿，避免留下“图片”空胶囊。 */
  async function handleMediaCancelled(e: CustomEvent<{ capsuleId: string | null }>) {
    const targetId = e.detail?.capsuleId;
    if (!targetId) return;
    if (draftCreatedForAttach && targetId === draftId && !currentMarkdown()) {
      draftId = null;
      draftBaseContent = null;
      await Native.permanentlyDeleteCapsule(targetId).catch((err: any) =>
        console.error("cleanup draft failed", err),
      );
    }
    draftCreatedForAttach = false;
  }

  function handleMediaChange() {
    // 图片已入库：草稿不再是纯占位，后续取消不应回收
    draftCreatedForAttach = false;
  }

  // ── 语音（音量键语音 / 切语音按钮） ──────────────────────────────────────────
  async function startVoiceCapture() {
    if (voiceRecording || voiceStarting) return;
    voiceStarting = true;
    const currentTrace = $routeState.params.get("traceId") || "";
    try {
      const state = await Native.getVoiceCaptureState(true).catch(() => null);
      // 用户在 SPA 就绪前已松手：不启动幽灵录音，保持键盘输入
      if (
        mode === "voice" &&
        state?.endedTraceId &&
        currentTrace &&
        state.endedTraceId === currentTrace
      ) {
        toast("已松开，转为键盘输入");
        return;
      }
      // 宿主 WebView JS 未就绪期间派发的 voiceFinal 会被丢弃：从桥内兜底取回文本（一次性），
      // 与事件流去重（同一 traceId 只消费一次），且不再重复开录。
      if (
        mode === "voice" &&
        state?.lastFinalText &&
        lastConsumedFinalTrace !== (state.lastFinalTraceId ?? "")
      ) {
        const recovered = String(state.lastFinalText).trim();
        if (recovered) {
          // 兜底恢复同样走权威定稿通道（无草稿时回落追加，applyFinal 内部 clear）
          if (voiceDraft.applyFinal(recovered)) voiceContributed = true;
          voiceRecording = false;
          voiceLatched = false;
          voicePartial = "";
          toast("已识别语音内容");
          return;
        }
      }
      if (state?.active) {
        if (state.traceId && currentTrace && state.traceId !== currentTrace) {
          // 旧会话仍在录：停掉后再起新会话
          stopVoiceCapture(true);
          await new Promise((r) => setTimeout(r, 250));
        } else {
          voiceRecording = true;
          if (pendingVoiceStop) stopVoiceCapture();
          return;
        }
      }
      await Native.startVoiceCapture();
      voiceRecording = true;
      voicePartial = "";
      if (pendingVoiceStop) stopVoiceCapture();
    } catch (e: any) {
      const msg = String(e?.message || e);
      if (msg.includes("mic_permission_denied")) {
        const res = await Native.requestPermission("microphone").catch(() => null);
        if ((res as any)?.granted) {
          voiceStarting = false;
          await startVoiceCapture();
          return;
        }
        toast("请允许麦克风权限");
      } else if (msg.includes("model_not_installed")) {
        toast("语音模型未安装");
      } else {
        toast("语音启动失败");
      }
    } finally {
      voiceStarting = false;
    }
  }

  function stopVoiceCapture(reset = false) {
    voiceLatched = false;
    voicePartial = "";
    voiceLevel = 0;
    if (voiceStarting) {
      pendingVoiceStop = true;
      return;
    }
    if (!voiceRecording && !reset) return;
    voiceRecording = false;
    void Native.stopVoiceCapture().catch(() => {});
  }

  function toggleVoice() {
    if (voiceRecording || voiceLatched) stopVoiceCapture();
    else void startVoiceCapture();
  }

  function goBack() {
    stopVoiceCapture(true);
    if (isHostCapture) {
      // 悬浮宿主：取消关窗（缺省 reason=cancel，宿主静默退场）；rpc 失败兜底回 Home
      void Native.closeCaptureHost().catch(() => navigate("#/home"));
      return;
    }
    navigate("#/home");
  }

  /** Capture 可能晚于 voiceFinal 事件重放挂载：由全局 store 兜底消费。 */
  $: consumeVoiceFinal($lastVoiceFinal);

  function consumeVoiceFinal(payload: VoiceFinalPayload | null) {
    if (!payload) return;
    // 只在录入页消费；其他页面（含 Settings 手动语音）不抢文本
    if ($routeState.route !== "/capture") return;
    if (Date.now() - payload.createdAt > 30_000) {
      lastVoiceFinal.set(null);
      return;
    }
    const currentTrace = $routeState.params.get("traceId") || "";
    if (payload.traceId && currentTrace && payload.traceId !== currentTrace) return;
    lastVoiceFinal.set(null);
    voiceRecording = false;
    voiceLatched = false;
    voicePartial = "";
    const text = payload.text.trim();
    if (text) {
      // 定稿权威覆盖暂存段（前缀破坏时 applyFinal 内部回落追加/暂挂），内部已 clear
      if (voiceDraft.applyFinal(text)) {
        voiceContributed = true;
        editorRef?.scrollContentToEnd();
      }
    }
    // 保存等待者放行：final 已消费（或暂挂），handleSave 无需再等
    resolveVoiceStop();
    lastConsumedFinalTrace = payload.traceId ?? "";
  }

  onMount(() => {
    const unsubs: Array<() => void> = [
      Native.on("voicePartial", (p: any) => {
        if (voiceRecording || voiceStarting) {
          voicePartial = p.text || "";
          // 全量快照 replace 暂存段（tracker 内部有聚焦守卫/重锚/降级），strip 始终显示
          if (voiceDraft.applyPartial(p.text || "")) {
            voiceContributed = true;
            // 长语音跟随：写入成功后滚到最新转写（内容增长时新文本在底部）
            editorRef?.scrollContentToEnd();
          }
        }
      }),
      Native.on("voiceLevel", (p: any) => {
        if (voiceRecording || voiceStarting) voiceLevel = p.level ?? 0;
      }),
      Native.on("voiceError", (p: any) => {
        if ($routeState.route !== "/capture") return;
        const code = String(p?.error || "");
        voiceRecording = false;
        voiceLatched = false;
        voicePartial = "";
        voiceLevel = 0;
        // 出错即作废暂存锚点：后续不会再有 final replace，留着只会让下一次会话误判
        voiceDraft.clear();
        // 保存等待者放行（不会有 final 了）
        resolveVoiceStop();
        if (code === "released_before_ready") toast("已松开，转为键盘输入");
        else if (code === "mic_permission_denied") toast("请允许麦克风权限");
        else if (code === "model_not_installed") toast("语音模型未安装");
        else if (code === "recognition_failed") toast("语音识别失败");
        else if (code === "voice_capture_not_available") toast("语音不可用");
      }),
      Native.on("volumeSession", (p: any) => {
        const currentTrace = $routeState.params.get("traceId") || "";
        if (p?.traceId && currentTrace && p.traceId !== currentTrace) return;
        if (p?.type === "latched") {
          voiceLatched = true;
          return;
        }
        if (p?.type === "keyUp") {
          if (p.latched) {
            voiceLatched = true;
            return;
          }
          voiceLatched = false;
          if (voiceRecording || voiceStarting) stopVoiceCapture();
          else pendingVoiceStop = true;
        }
        if (p?.type === "stopTap") {
          voiceLatched = false;
          stopVoiceCapture();
        }
      }),
    ];
    return () => unsubs.forEach((u) => u());
  });

  onDestroy(() => {
    // 组件销毁（含 goBack 离开后保活池逐出）：暂存锚点作废。
    // 注意 stopVoiceCapture 本身不 clear —— keyUp 停录后 final 仍会到达，
    // 需保留锚点让定稿 replace 暂存段；clear 会导致 final 回落追加产生重复文本。
    voiceDraft.clear();
    stopVoiceCapture(true);
  });

  onMount(async () => {
    // D-11：默认类型 = 设置「默认胶囊类型」（FAB/磁贴/通知键盘优先入口）
    try {
      const s = await Native.getSettings();
      capsuleTypeValue = s.defaultCapsuleType || "BLUE";
    } catch {
      /* 保底 BLUE */
    }
    // 键盘模式自动聚焦改由 SiyuanEditor autofocus（vditor 就绪后拉焦点）；
    // 旧 200ms 定时焦点在延迟初始化下会落空，已移除。
  });

  function handleMarkdownChange(_e: CustomEvent<{ markdown: string }>) {
    // 内容真相源 = vditor 实例，保存时取值（getMarkdown）
    // 用户输入停歇时把暂挂的语音定稿落入编辑器（change 事件 300ms 防抖已存在，天然节流）；
    // 落入成功也算语音贡献（mixed 标注）
    if (voiceDraft.flushPendingFinal()) voiceContributed = true;
  }

  // ── 停录后 final 的事件驱动等待（替代旧固定 600ms sleep）─────────────────────
  // 流式文本已经 partial replace 在框内，超时放行保存内容依然完整，final 只是润色：
  // 定稿到达（consumeVoiceFinal）或出错（voiceError）即刻放行，上限 3s 兜底。
  let voiceStopWaiters: Array<() => void> = [];
  function waitVoiceStop(ms: number): Promise<void> {
    return new Promise((resolve) => {
      const timer = setTimeout(done, ms);
      function done() {
        clearTimeout(timer);
        voiceStopWaiters = voiceStopWaiters.filter((w) => w !== done);
        resolve();
      }
      voiceStopWaiters.push(done);
    });
  }
  function resolveVoiceStop() {
    voiceStopWaiters.forEach((w) => w());
    voiceStopWaiters = [];
  }

  async function handleSave() {
    if (saving) return;
    if (voiceRecording || voiceLatched) {
      stopVoiceCapture();
      // 事件驱动等待定稿回调（applyFinal 后 / voiceError / 3s 超时三者任一即放行）
      await waitVoiceStop(3000);
    }
    const content = (editorRef?.getMarkdown() || "").trim();
    if (!content) {
      toast("空内容不可保存");
      return;
    }
    saving = true;
    try {
      await Native.saveCapsule({
        id: draftId || undefined,
        content,
        capsuleType: capsuleTypeValue,
        source: source || "home",
        // S4：有语音贡献 → mixed（旧链路语义）；桥随保存把录音 WAV 补挂到 voiceRecordingPath
        inputMethod: voiceContributed ? "mixed" : "manual",
        // 25 号 X2 / X6：待办行由原生按正文同步（这里不再传 todoItems）；落到既有草稿时带基线
        ...(draftId && draftBaseContent !== null ? { baseContent: draftBaseContent } : {}),
      } as any);
      toast("已保存");
      if (isHostCapture) {
        // 保存成功关窗（08 号 T1.1）：reason=saved → 宿主 SAVE_SUCCESS 触感 + 收缩退场
        void Native.closeCaptureHost({ reason: "saved" }).catch(() => navigate("#/home"));
      } else {
        navigate("#/home");
      }
    } catch (err: any) {
      toast("保存失败：" + String(err?.message || err));
    } finally {
      saving = false;
    }
  }

  function handleVoiceHint() {
    toggleVoice();
  }
</script>

<!-- 08 号 T1.9/T1.5：面板同底（近实色磨砂 + 1px 细描边），去嵌套白卡；
     原生 CaptureHostCard 只出 26dp 圆角 + 投影，卡片表面全部由本页自绘。 -->
<div class="capture" data-testid="quick-capture-sheet" style={visibleH ? `height:${visibleH}` : undefined}>
  <SystemHealthBanner />
  <div class="capture-body">
    {#if voiceRecording || voiceLatched || voicePartial}
      <!-- 语音条：录音=绿系 / latched=红系（色彩联想约定：语音绿、停止红） -->
      <div class="voice-strip" class:latched={voiceLatched} role="status">
        <span class="voice-dot" aria-hidden="true"></span>
        <span class="voice-text">
          {voicePartial || (voiceLatched ? "持续录音中 · 点停止或轻按音量键" : "正在听…")}
        </span>
        {#if voiceLatched}
          <button class="voice-stop" on:click={() => stopVoiceCapture()}>停止</button>
        {/if}
        <span
          class="voice-level"
          style={`width:${Math.round(Math.min(1, Math.max(0, voiceLevel)) * 100)}%`}
        ></span>
      </div>
    {/if}
    <div class="editor-shell">
      <SiyuanEditor
        bind:this={editorRef}
        bind:capsuleType={capsuleTypeValue}
        capsuleId={draftId}
        ensureCapsuleId={ensureMediaHost}
        initialMarkdown=""
        placeholder={placeholderText}
        voiceEnabled={false}
        panelTinted
        autofocus={mode === "keyboard"}
        on:change={handleMarkdownChange}
        on:mediaChange={handleMediaChange}
        on:mediaCancelled={handleMediaCancelled}
        on:voiceHint={handleVoiceHint}
      >
        <!-- 返回按钮与类型选择同一行（无标题行，卡片更紧凑） -->
        <button class="back-btn" slot="typeLeading" on:click={goBack} aria-label="返回">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg>
        </button>
      </SiyuanEditor>
    </div>
    {#if capsuleTypeValue === "ORANGE"}
      <!-- ORANGE 条件提示（08 号 §4.6）：仅在待办类型出现，替代原常驻 hint -->
      <div class="cap-note" transition:fade={{ duration: 140 }} role="note">
        <span class="ndot" aria-hidden="true"></span>「- [ ] 」行自动落待办清单
      </div>
    {/if}
    <div class="actions">
      <button
        class="voice-btn"
        class:recording={voiceRecording}
        on:click={toggleVoice}
        aria-label={voiceRecording ? "停止语音" : "切语音"}
      >
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.91-3c-.49 0-.9.36-.98.85C16.52 14.2 14.47 16 12 16s-4.52-1.8-4.93-4.15c-.08-.49-.49-.85-.98-.85-.61 0-1.09.54-1 1.14.49 3 2.89 5.35 5.91 5.78V20c0 .55.45 1 1 1s1-.45 1-1v-2.08c3.02-.43 5.42-2.78 5.91-5.78.1-.6-.39-1.14-1-1.14z"/></svg>
        {voiceRecording ? "停止语音" : "切语音"}
      </button>
      <span class="grow"></span>
      <button class="save-btn" on:click={handleSave} disabled={saving} aria-label="保存">
        {saving ? "保存中…" : "保存"}
      </button>
    </div>
  </div>
</div>

<style>
  .capture {
    display: flex;
    flex-direction: column;
    height: 100%;
    /* 近实色磨砂面板（08 号 §4.4）：原生 Surface 透明，tint 94% 由 SPA 自绘 */
    background: rgba(var(--md-panel-tint-rgb), var(--md-panel-alpha));
    box-shadow: inset 0 0 0 1px var(--md-glass-stroke);
    border-radius: 26px; /* 与宿主 clip(RBubble) 同值，描边随形 */
    /* 溢出收口在卡片内：高横幅 + 语音条组合下 flex 内容不得外溢出圆角卡
       （外溢会把操作行推出卡底裁掉 —— 长语音时「停止语音」消失的根因之一） */
    overflow: hidden;
    /* 原标题行承担的状态栏安全区移到页面根部（悬浮宿主内该值为 0，不受影响） */
    padding-top: env(safe-area-inset-top);
  }
  .back-btn {
    flex: none;
    width: 36px;
    height: 36px;
    background: none;
    border: none;
    color: var(--md-fg2);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    border-radius: 10px;
  }
  .back-btn svg { width: 20px; height: 20px; fill: currentColor; }
  .back-btn:active { background: var(--md-divider); }
  .capture-body {
    flex: 1;
    display: flex;
    flex-direction: column;
    min-height: 0;
    width: 100%;
    max-width: 640px;
    margin: 0 auto;
    padding-bottom: max(12px, env(safe-area-inset-bottom));
  }
  /* 编辑区与面板同底（去嵌套白卡），仅上下 1px 分隔 —— ColorOS 凌动便签式。
     min-height 120（原 160）：高横幅 + 语音条常驻（长语音）时给 flex 留收缩余量，
     保证操作行（停止语音/保存）永远在卡内可见 —— 160 时三者合计顶死卡高被裁切。 */
  .editor-shell {
    flex: 1;
    min-height: 120px;
    display: flex;
    flex-direction: column;
    overflow-y: auto;
    border-top: 1px solid var(--md-divider);
    border-bottom: 1px solid var(--md-divider);
    margin: 8px 0 0;
  }
  .cap-note {
    display: flex;
    align-items: center;
    gap: 6px;
    padding: 6px 16px 0;
    font-size: 11px;
    color: var(--cap-orange-ink);
  }
  .cap-note .ndot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: var(--md-orange);
    flex: none;
  }
  .actions {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 8px 16px 0;
  }
  /* 语音 pill：绿 tint + 绿描边 + 语义墨绿；录音中 → 红系（v3 §7.4「按住说话」同语言） */
  .voice-btn {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    min-height: 44px;
    padding: 0 14px;
    border-radius: var(--md-r-pill);
    border: 1px solid color-mix(in srgb, var(--md-green) 30%, transparent);
    background: color-mix(in srgb, var(--md-green) 13%, transparent);
    color: var(--cap-green-ink);
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    white-space: nowrap;
  }
  .voice-btn svg { width: 16px; height: 16px; fill: currentColor; }
  .voice-btn.recording {
    background: color-mix(in srgb, var(--md-error) 11%, transparent);
    border-color: color-mix(in srgb, var(--md-error) 34%, transparent);
    color: var(--cap-red-ink);
  }
  /* 语音条：录音=绿系 / latched=红系 */
  .voice-strip {
    position: relative;
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 8px 16px 0;
    padding: 8px 12px 10px;
    min-height: 44px;
    border-radius: var(--md-r-paper-card);
    background: color-mix(in srgb, var(--md-green) 10%, transparent);
    border: 1px solid color-mix(in srgb, var(--md-green) 24%, transparent);
    color: var(--md-fg);
    font-size: 13px;
    overflow: hidden;
  }
  .voice-strip.latched {
    background: color-mix(in srgb, var(--md-error) 10%, transparent);
    border-color: color-mix(in srgb, var(--md-error) 30%, transparent);
  }
  .voice-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: var(--md-green);
    flex: none;
  }
  .voice-strip.latched .voice-dot { background: var(--md-error); }
  /* 长语音可读性：转写快照 2 行 clamp（原单行省略号）。高度有界（配合横幅限高），
     既不把操作行顶出卡片，又能看到更多实时转写内容。 */
  .voice-text {
    flex: 1;
    min-width: 0;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
    white-space: normal;
    word-break: break-all;
  }
  .voice-stop {
    flex: none;
    min-height: 32px;
    padding: 0 12px;
    border: none;
    border-radius: 999px;
    background: var(--md-error);
    color: #fff;
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
  }
  .voice-level {
    position: absolute;
    left: 0;
    bottom: 0;
    height: 3px;
    background: var(--md-green);
    transition: width 80ms linear;
  }
  .voice-strip.latched .voice-level { background: var(--md-error); }
  .grow { flex: 1; }
  .save-btn {
    min-height: 44px;
    padding: 0 22px;
    border: none;
    border-radius: var(--md-r-pill);
    background: var(--md-accent);
    color: #fff;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    white-space: nowrap;
    box-shadow: 0 2px 10px color-mix(in srgb, var(--md-accent) 28%, transparent);
  }
  .save-btn:disabled { opacity: 0.6; }

  /* ── 自适应断点（08 号 T1.10 / 设计稿 §7.1）────────────────────────────── */
  /* 窄卡 ≤380px：chips 32px · 操作行内距收紧 · 语音 pill 字号降档 */
  @media (max-width: 380px) {
    .capture :global(.type-chip) {
      min-height: 32px;
      height: 32px;
      padding: 0 10px;
      font-size: 12px;
    }
    .capture :global(.type-chip::after) { inset: -6px -2px; }
    .capture :global(.command-bar) { gap: 0; }
    .actions { padding: 6px 10px 0; }
    .voice-btn { font-size: 12px; padding: 0 10px; }
    .save-btn { padding: 0 18px; }
  }
  /* 横屏 ≤480px 高视口：编辑区 120px 起步、语音条贴边收紧 */
  @media (max-height: 480px) {
    .editor-shell { min-height: 120px; margin-top: 4px; }
    .voice-strip { margin: 4px 8px 0; }
    .capture :global(.type-picker) { padding: 2px 8px; }
    .capture :global(.command-bar) { height: 36px; }
    .capture :global(.cmd-btn) { height: 36px; }
    .actions { padding-top: 4px; }
  }
  /* ≥600px 宽视口：内容自然铺开，密度不变（卡片已限宽 640，不会出现超宽行） */
  @media (min-width: 600px) {
    .capture-body { padding-bottom: max(16px, env(safe-area-inset-bottom)); }
  }
</style>
