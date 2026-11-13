<script lang="ts">
  import { onMount, onDestroy, createEventDispatcher } from "svelte";
  import Vditor from "vditor";
  import "vditor/dist/index.css";

  /**
   * Vditor 封装（思源笔记同厂 markdown 编辑器），替代自研 RichMarkdownField。
   * - 离线：runtime 资源从 `./vditor/dist/...` 加载（构建期由 vite 插件整体拷贝
   *   node_modules/vditor/dist → assets/web/vditor/dist），不访问外网 CDN。
   * - keep-alive 路由：组件不重挂载；`initialMarkdown`（store）变化时回填编辑器。
   * - flush-on-leave：`flush()` 立即把最新 markdown 以 change 事件同步到父级 store。
   */
  export let initialMarkdown: string = "";
  export let placeholder: string = "";

  const dispatch = createEventDispatcher<{ change: { markdown: string } }>();

  let el: HTMLDivElement;
  let vditor: Vditor | null = null;
  let ready = false;
  /** after() 尚未触发时暂存 store 值；null = 无暂存。 */
  let pendingValue: string | null = null;
  let debounceTimer: ReturnType<typeof setTimeout> | null = null;
  const CHANGE_DEBOUNCE_MS = 300;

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

  onMount(() => {
    vditor = new Vditor(el, {
      cdn: "./vditor", // 相对路径 → assets/web/vditor/dist/
      mode: "wysiwyg",
      lang: "zh_CN",
      value: initialMarkdown,
      placeholder,
      cache: { enable: false },
      // 顶部操作保留 EditorToolbar（back/attach/Done），内置工具栏隐藏
      toolbar: [],
      minHeight: 240,
      input: (value: string) => scheduleChange(value),
      after: () => {
        ready = true;
        const v = vditor as Vditor;
        if (pendingValue !== null && pendingValue !== v.getValue()) {
          v.setValue(pendingValue, true);
        }
        pendingValue = null;
      },
    });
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

<div class="siyuan-editor" bind:this={el}></div>

<style>
  .siyuan-editor {
    display: flex;
    flex-direction: column;
    min-height: 0;
  }
  /* 融入页面：去边框圆角、随内容自动增高（外层 editor-body 滚动） */
  .siyuan-editor :global(.vditor) {
    border: none;
    border-radius: 0;
  }
  .siyuan-editor :global(.vditor-toolbar) {
    display: none;
  }
</style>
