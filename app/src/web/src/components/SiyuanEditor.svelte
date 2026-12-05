<script lang="ts">
  import { onMount, onDestroy, createEventDispatcher } from "svelte";
  import { fade, fly } from "svelte/transition";
  // vditor 动态分块：编辑器全家桶不再打进主 bundle（SPA 首帧解析减负），
  // initVditor 时按需拉取（本地 asset，毫秒级）。类型引用保留静态。
  import type Vditor from "vditor";
  import "vditor/dist/index.css";
  import { Native, newMediaPickRequestId, type MediaItemJson } from "../bridge/native";
  import { toast } from "../lib/toast";
  import {
    MAIN_TOOLBAR_ITEMS,
    MEDIA_BAR_ITEMS,
    MORE_PANEL_ITEMS,
    buildCommandToolbar,
    execCommand,
    isCommandActive,
    type ToolbarItemDef,
  } from "../lib/vditorCommands";
  import CapsuleTypePicker from "./CapsuleTypePicker.svelte";

  /**
   * MindDump 统一 Vditor 编辑器组件（Editor / Capture / 音量键 Capture 共用）。
   *
   * 组件内收口：
   * - 胶囊类别选择（五色 chips，不含列表筛选用的 ALL）；
   * - Vditor 实例生命周期（mount / destroy / keep-alive 回填 / flush-on-leave）；
   * - 自绘工具栏主行 + 更多面板（08 号 T1.7）：内置命令按钮仅作命令通道（display:none），
   *   命令驱动与激活态镜像见 lib/vditorCommands；
   * - 选图请求 requestId 归属（保活路由下只处理本组件发起的 mediaPicked）；
   * - 选图 → attachMediaItems 入库 → 同源 /media/ URL 内联插入；
   * - 页面只需提供胶囊 id（或 ensureCapsuleId 惰性创建草稿）。
   *
   * 页面保留：待办轨、保存/草稿/回收站等业务语义。
   */
  export let initialMarkdown: string = "";
  export let placeholder: string = "";
  /** 当前承载图片的胶囊 id；为空时通过 [ensureCapsuleId] 获取/创建。 */
  export let capsuleId: string | null = null;
  /** 选图前确保有宿主胶囊（Capture 首次插图需要先落草稿）；返回 null 表示失败。 */
  export let ensureCapsuleId: (() => Promise<string | null>) | null = null;
  /** 胶囊类别（五色语义名）；父组件可 bind:capsuleType 或监听 typeChange。 */
  export let capsuleType: string = "BLUE";
  /** 是否显示类别选择（默认显示；只读预览场景可关闭）。 */
  export let showTypePicker: boolean = true;
  /** 是否显示相册/拍照入口（更多面板内；ORANGE 等场景可关闭）。 */
  export let mediaEnabled: boolean = true;
  /** 是否显示语音入口（仅编辑页更多面板）。 */
  export let voiceEnabled: boolean = true;
  /** 面板同底（08 号 T1.9）：录入卡 true → vditor 底透明融入磨砂面板；编辑页 false → surface 白卡。 */
  export let panelTinted: boolean = false;
  /** 就绪后自动拉焦点（键盘模式 Capture 用；原先 200ms 定时焦点在延迟初始化下会落空）。 */
  export let autofocus: boolean = false;

  const dispatch = createEventDispatcher<{
    change: { markdown: string };
    typeChange: { capsuleType: string };
    mediaChange: { items: MediaItemJson[]; added: MediaItemJson[] };
    mediaCancelled: { capsuleId: string | null };
    mediaError: { capsuleId: string | null; error: string };
    voiceHint: void;
  }>();

  let el: HTMLDivElement;
  let vditor: Vditor | null = null;
  let ready = false;
  /** after() 尚未触发时暂存 store 值；null = 无暂存。 */
  let pendingValue: string | null = null;
  /** vditor 未就绪时暂存插入内容（语音 final 可能早于编辑器挂载）。 */
  let pendingInsert: string | null = null;
  let debounceTimer: ReturnType<typeof setTimeout> | null = null;
  const CHANGE_DEBOUNCE_MS = 300;

  let pendingPickId = "";
  let pendingPickCapsuleId: string | null = null;

  // ── 自绘工具栏（08 号 T1.7）：主行 + 更多面板 + 激活态镜像 ────────────────────
  let activeCommands: Record<string, boolean> = {};
  let moreOpen = false;
  let mirrorTimer: ReturnType<typeof setTimeout> | null = null;
  const MIRROR_COMMANDS = ["bold", "italic", "strike", "list", "check", "ordered-list", "quote", "code"];
  const reduceMotion =
    typeof matchMedia === "function" && matchMedia("(prefers-reduced-motion: reduce)").matches;

  /** 可见主行项：7 命令 + 媒体组（相册/拍照默认进命令栏，随 mediaEnabled）。 */
  $: mainItems = mediaEnabled ? [...MAIN_TOOLBAR_ITEMS, ...MEDIA_BAR_ITEMS] : MAIN_TOOLBAR_ITEMS;
  /** 更多面板项：格式长尾 + 语音（仅编辑页）。 */
  $: moreItems = MORE_PANEL_ITEMS.filter((item) => !item.editorOnly || voiceEnabled);

  /** 激活态镜像刷新（R5：vditor 在 keyup/input/mouseup 后防抖维护隐藏按钮 class，
   *  这里在原生 selectionchange 与本组件命令执行后兜底读一次，纯视觉无副作用）。 */
  function scheduleMirrorRefresh() {
    if (mirrorTimer) clearTimeout(mirrorTimer);
    mirrorTimer = setTimeout(() => {
      mirrorTimer = null;
      refreshCommandMirror();
    }, 60);
  }

  function refreshCommandMirror() {
    if (!vditor || !ready) return;
    const next: Record<string, boolean> = {};
    for (const name of MIRROR_COMMANDS) next[name] = isCommandActive(vditor, name);
    activeCommands = next;
  }

  /** 供页面扩展的统一命令入口（undo/redo/格式命令；媒体/语音由组件内部处理）。 */
  export function execToolbarCommand(name: string): boolean {
    const ok = execCommand(vditor, name);
    if (ok) scheduleMirrorRefresh();
    return ok;
  }

  function onCommandClick(item: ToolbarItemDef) {
    if (item.kind === "gallery" || item.kind === "camera") {
      moreOpen = false; // 插图类执行后自动关面板（设计稿 §8.3）
      void pickMedia(item.kind);
      return;
    }
    if (item.kind === "voice") {
      moreOpen = false;
      dispatch("voiceHint");
      return;
    }
    // 格式命令：执行 + 刷新镜像；更多面板保持打开
    execToolbarCommand(item.name);
  }

  function scheduleChange(value: string) {
    if (debounceTimer) clearTimeout(debounceTimer);
    debounceTimer = setTimeout(() => {
      debounceTimer = null;
      dispatch("change", { markdown: value });
    }, CHANGE_DEBOUNCE_MS);
  }

  /** flush-on-leave：清掉挂起的防抖，立即派发最新内容（dispatch 为同步）。 */
  export function flush(): void {
    if (debounceTimer) {
      clearTimeout(debounceTimer);
      debounceTimer = null;
    }
    if (vditor && ready) dispatch("change", { markdown: vditor.getValue() });
  }

  let lastInputAt = 0;
  const IDLE_AFTER_INPUT_MS = 400;

  /** 编辑器 DOM 是否持有焦点（语音 partial 写入守卫用：聚焦期间 setValue 会重置光标，故跳过写入）。 */
  export function isFocused(): boolean {
    const active = document.activeElement;
    return !!active && !!el && el.contains(active);
  }

  /** vditor 是否正在被输入（有焦点且 400ms 内有击键）。别处的变更要等它空闲再套用（25 号 R1）。 */
  export function isEditing(): boolean {
    return isFocused() && Date.now() - lastInputAt < IDLE_AFTER_INPUT_MS;
  }

  /** 供父组件 bind:this 直取最新 markdown。 */
  export function getMarkdown(): string {
    if (vditor && ready) return vditor.getValue();
    return pendingValue ?? initialMarkdown;
  }

  /** D-09：在光标处插入 Markdown（内联图片 ![](url) 等），并触发 change 同步 store。
   *  编辑器未聚焦时追加到正文末尾（避免图片跑到开头）。 */
  export function insertMarkdown(md: string): void {
    if (!vditor || !ready) {
      pendingInsert = pendingInsert ? `${pendingInsert}\n${md}` : md;
      return;
    }
    const active = document.activeElement;
    const focusedInside = !!active && el.contains(active);
    if (!focusedInside) {
      const current = vditor.getValue();
      vditor.setValue(current ? `${current}\n\n${md}` : md, true);
      dispatch("change", { markdown: vditor.getValue() });
      return;
    }
    vditor.insertValue(md);
    dispatch("change", { markdown: vditor.getValue() });
  }

  /** 供父组件重置编辑器内容（录入页每次进入清空上一会话残留）。 */
  export function setMarkdown(md: string): void {
    if (vditor && ready) {
      vditor.setValue(md, true);
      dispatch("change", { markdown: md });
    } else {
      pendingValue = md;
    }
  }

  /** 键盘输入模式：确保编辑器获得焦点（后续 IME 由原生侧 showSoftInput 配合）。 */
  export function focus(): void {
    if (!vditor || !ready) return;
    vditor.focus();
  }

  /** 内容滚动到底（长语音流式转写跟随）：partial 持续 replace 写入时新文本在底部，
   *  不跟随则用户看不到正在生成的最新转写。滚动容器取最近的实际滚动祖先
   *  （录入页 = .editor-shell），找不到时兜底自身。 */
  export function scrollContentToEnd(): void {
    if (!el || !vditor || !ready) return;
    const scroller = (el.closest(".editor-shell") as HTMLElement | null) ?? el;
    scroller.scrollTop = scroller.scrollHeight;
  }

  function handleTypeChange(e: CustomEvent<string>) {
    if (e.detail === capsuleType) return;
    capsuleType = e.detail;
    dispatch("typeChange", { capsuleType });
  }

  /** 页面切换/新录入时清掉未完成的选图请求（避免迟到的结果串到新页面）。 */
  export function resetMediaSession(): void {
    const targetId = pendingPickCapsuleId;
    pendingPickId = "";
    pendingPickCapsuleId = null;
    if (targetId) dispatch("mediaCancelled", { capsuleId: targetId });
  }

  /** 统一媒体入口：顶部栏与编辑器工具栏都调用它，页面不再各自处理 mediaPicked。 */
  export async function pickMedia(source: "gallery" | "camera"): Promise<void> {
    if (!mediaEnabled || pendingPickId) return;

    // 相机权限预检（06 号计划 A6）：拒绝后回退相册，不阻断文本编辑。
    if (source === "camera") {
      try {
        const status = await Native.getPermissionStatus(["camera"]);
        const camera = status.items.find((item) => item.id === "camera");
        if (camera && !camera.granted) {
          if (camera.action === "request") {
            const result = await Native.requestPermission("camera");
            if (result.result !== "granted") {
              toast("相机权限未开启，可从相册选择图片");
              return;
            }
          } else {
            toast("相机权限未开启，可从相册选择图片");
            return;
          }
        }
      } catch (error) {
        // 预检失败不阻断原流程；由原生 host 返回真实错误。
        console.warn("camera permission preflight failed", error);
      }
    }

    let targetId = capsuleId;
    if (!targetId && ensureCapsuleId) {
      try {
        targetId = await ensureCapsuleId();
      } catch (e: any) {
        console.error("ensureCapsuleId failed", e);
        dispatch("mediaError", { capsuleId: null, error: String(e?.message || e) });
        toast("插图失败，请重试");
        return;
      }
    }
    if (!targetId) {
      dispatch("mediaError", { capsuleId: null, error: "media_host_not_ready" });
      // 有 ensureCapsuleId 时由页面负责具体错误提示（避免双重 toast）
      if (!ensureCapsuleId) toast("编辑器未就绪，请稍后重试");
      return;
    }

    pendingPickCapsuleId = targetId;
    pendingPickId = newMediaPickRequestId();
    try {
      await Native.pickMedia(source, pendingPickId);
    } catch (e: any) {
      pendingPickId = "";
      pendingPickCapsuleId = null;
      console.error("pickMedia failed", e);
      dispatch("mediaError", { capsuleId: targetId, error: String(e?.message || e) });
      toast("无法打开选择器");
    }
  }

  // store（editorStore.markdown）是内容真相源：载入新胶囊后 prop 变化 → 回填。
  // 用户输入回流的 change 与 getValue() 相同 → 跳过 setValue，避免光标跳动。
  $: syncFromStore(initialMarkdown);

  // placeholder 动态跟随（08 号 T1.9 类型相关提示）：vditor 经 CSS attr(placeholder) 渲染，
  // 公开 DOM 契约 = .vditor-reset[placeholder]，直接更新属性即可热生效。
  $: syncPlaceholder(placeholder, ready);

  function syncPlaceholder(_ph: string, isReady: boolean) {
    if (!isReady || !el) return;
    const reset = el.querySelector(".vditor-wysiwyg .vditor-reset");
    if (reset) reset.setAttribute("placeholder", _ph);
  }

  function syncFromStore(md: string) {
    if (!vditor || !ready) {
      pendingValue = md;
      return;
    }
    if (md === vditor.getValue()) return;
    vditor.setValue(md, true);
  }

  function buildToolbar(): any[] {
    // 08 号 T1.7：仅保留 13 命令项（保证 elements 键齐全）；按钮经 CSS display:none 隐藏，
    // gallery/camera/voice 不再注册（更多面板直调）。
    return buildCommandToolbar();
  }

  function initVditor() {
    if (vditor || !el) return;
    // 动态拉取 vditor 分块（本地 asset）→ 建实例；ready/缓冲回填语义与直挂一致
    import("vditor").then(({ default: VditorCtor }) => {
      if (vditor || !el) return;
      console.log(`[MindDump][perf] vditor_chunk at=${Math.round(performance.now())}ms`);
      vditor = new VditorCtor(el, {
        cdn: "./vditor", // 相对路径 → assets/web/vditor/dist/
        mode: "wysiwyg",
        lang: "zh_CN",
        value: initialMarkdown,
        placeholder,
        cache: { enable: false },
        toolbar: buildToolbar(),
        toolbarConfig: { pin: true },
        minHeight: 240,
        input: (value: string) => {
          lastInputAt = Date.now();
          scheduleChange(value);
          scheduleMirrorRefresh();
        },
        after: () => {
          ready = true;
          console.log(`[MindDump][perf] vditor_ready at=${Math.round(performance.now())}ms`);
          const v = vditor as Vditor;
          if (pendingValue !== null && pendingValue !== v.getValue()) {
            v.setValue(pendingValue, true);
          }
          pendingValue = null;
          if (pendingInsert) {
            const text = pendingInsert;
            pendingInsert = null;
            v.insertValue(text);
            dispatch("change", { markdown: v.getValue() });
          }
          refreshCommandMirror();
          // 键盘模式自动聚焦：就绪后下一帧拉焦点（延迟初始化后接管旧 200ms 定时焦点）
          if (autofocus) requestAnimationFrame(() => vditor?.focus());
        },
      });
    });
  }

  onMount(() => {
    // R5 兜底：纯键盘移动光标时 select 回调不触发，靠 selectionchange 拉镜像
    document.addEventListener("selectionchange", scheduleMirrorRefresh);
    // 首帧先行（快速录入显示速度优化）：Capture 录音态/骨架先上屏，Vditor 初始化
    // （重 CPU，含 lute 装载）挪到两帧之后执行；语音 final 走 pendingInsert 缓冲、
    // 键盘文本走 pendingValue 回填，晚到内容零丢失，语义不变。
    let rafHandle = requestAnimationFrame(() => {
      rafHandle = requestAnimationFrame(initVditor);
    });

    const unsubMedia = Native.on("mediaPicked", async (payload: any) => {
      // 保活路由：Editor/Capture 同时挂载，靠 requestId 只处理本组件发起的选图
      if (payload?.requestId) {
        if (payload.requestId !== pendingPickId) return;
      } else if (!pendingPickId) {
        return;
      }
      const targetId = pendingPickCapsuleId;
      pendingPickId = "";
      pendingPickCapsuleId = null;
      const uris: string[] = payload?.uris || [];

      // 用户取消：页面可据此回收为插图临时创建的草稿
      if (uris.length === 0) {
        dispatch("mediaCancelled", { capsuleId: targetId });
        return;
      }
      if (!targetId) return;

      try {
        const res = await Native.attachMediaItems(
          targetId,
          uris.map((uri: string) => ({ uri, mimeType: "image/*" })),
        );
        const items = res?.items || [];
        // 桥显式回传本次新增行；旧 bridge 无 added 时按请求数量取尾部兜底
        const added = res?.added?.length ? res.added : items.slice(-uris.length);
        dispatch("mediaChange", { items, added });

        // 用户已离开/切到别的胶囊：图已入库，但不再插入当前编辑器 DOM
        if (capsuleId !== targetId) return;
        // 内联 URL 必须用桥回传的同源 /media/ 地址（content:// 在 WebView 内不可渲染）
        const srcs = added.map((m) => m.uri).filter(Boolean);
        if (srcs.length) {
          insertMarkdown(srcs.map((uri) => `![](${uri})`).join("\n"));
        }
      } catch (e: any) {
        console.error("attachMediaItems failed", e);
        dispatch("mediaError", { capsuleId: targetId, error: String(e?.message || e) });
        toast("插图失败，请重试");
      }
    });

    return () => {
      cancelAnimationFrame(rafHandle);
      // 双帧延迟窗口内即被销毁（快速关卡）：initVditor 未跑，无实例需要清理
      unsubMedia();
      document.removeEventListener("selectionchange", scheduleMirrorRefresh);
    };
  });

  onDestroy(() => {
    flush();
    if (debounceTimer) clearTimeout(debounceTimer);
    if (mirrorTimer) clearTimeout(mirrorTimer);
    if (vditor) {
      vditor.destroy();
      vditor = null;
    }
  });
</script>

<div class="editor-component" class:panel-tinted={panelTinted}>
  {#if showTypePicker}
    <div class="type-row">
      {#if $$slots.typeLeading}
        <!-- 前置插槽：悬浮卡片把返回按钮放进类型行，省一行标题高度 -->
        <slot name="typeLeading" />
      {/if}
      <CapsuleTypePicker
        compact
        includeAll={false}
        selected={capsuleType}
        on:change={handleTypeChange}
      />
    </div>
  {/if}
  <!-- 自绘工具栏主行（08 号 T1.7）：内置工具栏隐藏（display:none 是唯一干净隐藏方式，
       :hover 复原陷阱见 R3），命令驱动/激活态镜像见 lib/vditorCommands。 -->
  <div class="command-bar" role="toolbar" aria-label="格式工具栏">
    {#each mainItems as item (item.name)}
      <button
        class="cmd-btn"
        class:active={activeCommands[item.name] === true}
        aria-label={item.label}
        aria-pressed={activeCommands[item.name] === true}
        on:click={() => onCommandClick(item)}
      >
        {@html item.icon}
      </button>
    {/each}
    <span class="bar-grow" aria-hidden="true"></span>
    <button class="cmd-btn more" aria-label="更多" on:click={() => (moreOpen = true)}>
      <svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M6 10c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm12 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm-6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"/></svg>
    </button>
  </div>
  <div class="siyuan-editor" bind:this={el}></div>
</div>

{#if moreOpen}
  <!-- 更多面板（08 号 §4.3）：底部滑出 sheet，scrim fade；插图类执行后自动关，格式类保持开 -->
  <div
    class="sheet-scrim"
    role="presentation"
    transition:fade={{ duration: reduceMotion ? 0 : 140 }}
    on:click={() => (moreOpen = false)}
    on:keydown={(e) => e.key === "Escape" && (moreOpen = false)}
  ></div>
  <div
    class="more-sheet"
    role="menu"
    aria-label="更多操作"
    transition:fly={{ y: 24, duration: reduceMotion ? 0 : 240 }}
  >
    <div class="more-grid">
      {#each moreItems as item (item.name)}
        <button class="more-item" role="menuitem" aria-label={item.label} on:click={() => onCommandClick(item)}>
          <span class="more-icon">{@html item.icon}</span>
          <span class="more-label">{item.label}</span>
        </button>
      {/each}
    </div>
  </div>
{/if}

<style>
  .editor-component {
    display: flex;
    flex-direction: column;
    min-height: 0;
    flex: 1;
  }
  .type-row {
    flex: none;
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 0; /* chips 横滚约束在容器内（溢出会顶破 paper-card 圆角） */
  }
  .type-row :global(.type-picker) {
    flex: 1;
    min-width: 0;
  }
  /* ── 自绘工具栏主行：图标 16px（≈正文字号）；舒展钮 36/间距 8，窄卡收缩钮 28/间距 4 ── */
  .command-bar {
    flex: none;
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 0 8px;
    border-bottom: 1px solid var(--md-divider);
  }
  .cmd-btn {
    position: relative;
    flex: 1 1 36px; /* 富余均摊、不足收缩，下限 28px 保证 10 项 + ⋯ 恒在一行 */
    min-width: 28px;
    max-width: 36px;
    height: 36px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: none;
    border: none;
    border-radius: 10px;
    color: var(--md-fg2);
    cursor: pointer;
  }
  /* 命中区外扩到 ≥44px（N1-10 教训，同 chips 手法）；间距由 gap 提供，外扩左右各 2px 不粘连 */
  .cmd-btn::after {
    content: "";
    position: absolute;
    inset: -4px -2px;
  }
  .cmd-btn svg {
    width: 16px;
    height: 16px;
    fill: none;
    stroke: currentColor;
  }
  .cmd-btn:active { background: var(--md-divider); }
  .cmd-btn.active {
    color: var(--md-accent);
    background: rgba(10, 132, 255, 0.10);
  }
  /* ⋯更多：三点图标小，定宽 22 收在卡内（窄卡 10 钮溢出时唯一被顶裁的钮——用户反馈修复） */
  .cmd-btn.more {
    flex: 0 0 22px;
    min-width: 22px;
  }
  @media (max-width: 380px) {
    .command-bar { gap: 4px; padding: 0 6px; }
  }
  .bar-grow { flex: 1; }
  .siyuan-editor {
    display: flex;
    flex-direction: column;
    min-height: 0;
    flex: 1;
  }
  /* 融入页面：去边框圆角、随内容自动增高（外层 editor-body 滚动）。
     vditor 主题变量接 SPA token（T-8 深色修复）：面板/文字色随 --md-surface/--md-fg 翻转，
     不再依赖 vditor 自带浅色主题白底。 */
  .siyuan-editor :global(.vditor) {
    border: none;
    border-radius: 0;
    background: transparent;
    --panel-background-color: var(--md-surface);
    --textarea-background-color: var(--md-surface);
    --textarea-text-color: var(--md-fg);
    --toolbar-background-color: var(--md-surface);
    --toolbar-icon-color: var(--md-fg2);
    --toolbar-icon-hover-color: var(--md-accent);
    --border-color: var(--md-divider);
    --heading-border-color: var(--md-divider);
    --blockquote-color: var(--md-fg2);
  }
  .siyuan-editor :global(.vditor-reset) {
    color: var(--md-fg);
  }
  /* 面板同底（08 号 T1.9）：录入卡编辑区透明，磨砂面板 tint 透出；置于基础规则之后以生效 */
  .editor-component.panel-tinted :global(.vditor) {
    --panel-background-color: transparent;
    --textarea-background-color: transparent;
    background: transparent;
  }
  /* 内置工具栏 = 命令通道（display:none 是唯一干净隐藏方式；保留按钮构造供 dispatchEvent） */
  .siyuan-editor :global(.vditor-toolbar) {
    display: none;
  }
  /* ── 更多面板 ───────────────────────────────────────────────── */
  .sheet-scrim {
    position: fixed;
    inset: 0;
    background: rgba(0, 0, 0, 0.32);
    z-index: 60;
  }
  .more-sheet {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 61;
    background: var(--md-surface);
    border-radius: var(--md-r-sheet) var(--md-r-sheet) 0 0;
    padding: 16px 16px max(16px, env(safe-area-inset-bottom));
    box-shadow: var(--md-glass-shadow);
  }
  .more-grid {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 8px;
  }
  .more-item {
    min-height: 64px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 6px;
    background: none;
    border: none;
    border-radius: 12px;
    color: var(--md-fg);
    cursor: pointer;
    font-size: 12px;
  }
  .more-item:active { background: var(--md-divider); }
  .more-icon {
    width: 44px;
    height: 32px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    border-radius: 10px;
    background: var(--md-canvas);
  }
  .more-icon :global(svg) { width: 20px; height: 20px; fill: var(--md-fg2); }
  .more-label { color: var(--md-fg2); }
</style>
