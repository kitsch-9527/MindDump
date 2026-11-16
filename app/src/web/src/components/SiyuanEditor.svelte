<script lang="ts">
  import { onMount, onDestroy, createEventDispatcher } from "svelte";
  import Vditor from "vditor";
  import "vditor/dist/index.css";
  import { Native, newMediaPickRequestId, type MediaItemJson } from "../bridge/native";
  import { toast } from "../lib/toast";
  import CapsuleTypePicker from "./CapsuleTypePicker.svelte";

  /**
   * MindDump 统一 Vditor 编辑器组件（Editor / Capture / 音量键 Capture 共用）。
   *
   * 组件内收口：
   * - 胶囊类别选择（五色 chips，不含列表筛选用的 ALL）；
   * - Vditor 实例生命周期（mount / destroy / keep-alive 回填 / flush-on-leave）；
   * - 工具栏定稿集（undo/redo | bold… | 相册/拍照 | 语音占位）；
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
  /** 是否显示相册/拍照按钮（ORANGE 等场景可关闭）。 */
  export let mediaEnabled: boolean = true;
  /** 是否显示语音入口。 */
  export let voiceEnabled: boolean = true;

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

  function syncFromStore(md: string) {
    if (!vditor || !ready) {
      pendingValue = md;
      return;
    }
    if (md === vditor.getValue()) return;
    vditor.setValue(md, true);
  }

  function buildToolbar(): any[] {
    const toolbar: any[] = [
      { name: "undo", tipPosition: "s" },
      { name: "redo", tipPosition: "s" },
      "|",
      { name: "bold", tipPosition: "s" },
      { name: "italic", tipPosition: "s" },
      { name: "strike", tipPosition: "s" },
      "|",
      { name: "list", tipPosition: "s" },
      { name: "ordered-list", tipPosition: "s" },
      { name: "check", tipPosition: "s" },
      "|",
      { name: "quote", tipPosition: "s" },
      { name: "code", tipPosition: "s" },
      "|",
    ];
    if (mediaEnabled) {
      toolbar.push(
        {
          // 相册：系统照片选择器；与拍照是两个独立按钮
          name: "gallery-insert",
          icon: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"/></svg>',
          tip: "从相册插入图片",
          tipPosition: "s",
          click: () => void pickMedia("gallery"),
        },
        {
          // 拍照：系统相机（FileProvider 输出），结果同样入库并内联
          name: "camera-insert",
          icon: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M20 5h-3.17L15 3H9L7.17 5H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-8 13c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.65 0-3 1.35-3 3s1.35 3 3 3 3-1.35 3-3-1.35-3-3-3z"/></svg>',
          tip: "拍照插入",
          tipPosition: "s",
          click: () => void pickMedia("camera"),
        },
      );
    }
    if (voiceEnabled) {
      toolbar.push({
        // 05 §6.6：语音追加入口（占位；随语音会话重构 M03 提供）
        name: "voice-append",
        icon: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.91-3c-.49 0-.9.36-.98.85C16.52 14.2 14.47 16 12 16s-4.52-1.8-4.93-4.15c-.08-.49-.49-.85-.98-.85-.61 0-1.09.54-1 1.14.49 3 2.89 5.35 5.91 5.78V20c0 .55.45 1 1 1s1-.45 1-1v-2.08c3.02-.43 5.42-2.78 5.91-5.78.1-.6-.39-1.14-1-1.14z"/></svg>',
        tip: "语音追加（随语音会话重构提供）",
        tipPosition: "s",
        click: () => dispatch("voiceHint"),
      });
    }
    return toolbar;
  }

  onMount(() => {
    vditor = new Vditor(el, {
      cdn: "./vditor", // 相对路径 → assets/web/vditor/dist/
      mode: "wysiwyg",
      lang: "zh_CN",
      value: initialMarkdown,
      placeholder,
      cache: { enable: false },
      toolbar: buildToolbar(),
      toolbarConfig: { pin: true },
      minHeight: 240,
      input: (value: string) => scheduleChange(value),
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
      },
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
      unsubMedia();
    };
  });

  onDestroy(() => {
    flush();
    if (debounceTimer) clearTimeout(debounceTimer);
    if (vditor) {
      vditor.destroy();
      vditor = null;
    }
  });
</script>

<div class="editor-component">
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
  <div class="siyuan-editor" bind:this={el}></div>
</div>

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
  }
  .siyuan-editor {
    display: flex;
    flex-direction: column;
    min-height: 0;
    flex: 1;
  }
  /* 融入页面：去边框圆角、随内容自动增高（外层 editor-body 滚动） */
  .siyuan-editor :global(.vditor) {
    border: none;
    border-radius: 0;
  }
  /* 工具栏可见（Vditor 内置），按 15 §① 命中 ≥44px 补 padding */
  .siyuan-editor :global(.vditor-toolbar) {
    border-bottom: 1px solid var(--md-divider);
    background: var(--md-canvas);
  }
  .siyuan-editor :global(.vditor-toolbar__item) {
    min-width: 44px;
    height: 44px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: var(--md-secondary);
  }
  .siyuan-editor :global(.vditor-toolbar__item:hover),
  .siyuan-editor :global(.vditor-toolbar__item--current) {
    color: var(--md-accent);
    background: transparent;
  }
</style>
