/**
 * 语音流式转写暂存段跟踪器（一期 · 纯逻辑，无 Svelte/定时器/DOM 依赖，可单测）。
 *
 * 冻结契约（原生桥已定）：
 * - `voicePartial` 载荷 `{"text","seq","engine"}`：text 是**全量快照**（已确认前缀 + 当前尾窗），
 *   必须用 replace 语义更新编辑框中的「语音暂存段」，不能追加。
 * - `voiceFinal` 载荷 `{"text","traceId"}`：权威定稿，覆盖暂存段；
 *   定稿前可能有一条 text 相同的 partial（replace 语义天然幂等）。
 * - `voiceError` 载荷 `{"error"}`。
 *
 * 核心思路：以「已锚前缀 prefix」为界 —— 编辑器内容 = 用户已有内容(prefix) + 语音暂存段。
 * partial 到达时把 prefix 之后的内容整体替换为最新快照；final 到达时做权威覆盖。
 * prefix 之外的区域绝不触碰，用户手工输入与语音转写互不踩踏。
 */

/** 编辑器最小接口（SiyuanEditor 组件已导出同名方法，结构化类型直接兼容）。 */
export interface VoiceDraftEditor {
  getMarkdown(): string;
  setMarkdown(md: string): void;
  insertMarkdown(md: string): void;
  /** 编辑器 DOM 是否持有焦点（document.activeElement 在容器内）。 */
  isFocused(): boolean;
  /** 是否正在被输入：isFocused 且 400ms 内有击键。 */
  isEditing(): boolean;
}

/** AI 预留缝：final 后处理（一期恒等；二期 LLM 润色在此钩子接入 —— partial 永远原始，final 可精修）。 */
export type VoiceFinalTransform = (text: string) => string;

/** 去掉尾部空白：锚前缀不携带尾换行，写入时统一用 "\n\n" 连接，保证分隔稳定可预测。 */
const trimTrailing = (s: string): string => s.replace(/\s+$/, "");

/** 暂挂中的定稿：final 到达时用户正在输入，先挂起等停歇再落。 */
interface PendingFinal {
  text: string;
  at: number;
}

export class VoiceDraftTracker {
  /** 已锚前缀（trimTrailing 后）；null = 尚无草稿（未写过任何 partial）。 */
  private prefix: string | null = null;
  /** 上一次实际写入编辑器的 partial 快照：用于「剥段重锚」识别暂存段尾部。 */
  private lastApplied = "";
  /** 连续重锚次数：一旦发生一次非重锚的成功写入（正常 replace/重新锚定）即清零；连续累计 ≥3 判定环境不可信。 */
  private reanchorCount = 0;
  /** 降级：重锚过多或回读漂移 → 不再写编辑器，partial 只留 strip 显示，杜绝重复追加死循环。 */
  private degraded = false;
  /** 用户输入暂挂的定稿（applyFinal 时 isEditing），经 flushPendingFinal 落入。 */
  private pendingFinal: PendingFinal | null = null;

  constructor(
    private getEditor: () => VoiceDraftEditor | null | undefined,
    private transformFinal: VoiceFinalTransform = (t) => t,
    /** 可注入时钟（测试用）；生产默认 Date.now。 */
    private now: () => number = Date.now,
  ) {}

  /**
   * 应用一条 partial 全量快照。返回是否实际写入编辑器（Capture 以此决定 voiceContributed）。
   * 聚焦期间跳过写入：setValue 会重置光标打断用户，此时暂存文本只在语音条（strip）显示。
   */
  applyPartial(text: string): boolean {
    if (!text) return false;
    const editor = this.getEditor();
    if (!editor) return false;
    // 聚焦守卫：用户正在打字时 setValue 重置光标，宁可只留 strip 显示
    if (editor.isFocused()) return false;
    // 降级后不再写编辑器（strip 仍显示），杜绝重复追加死循环
    if (this.degraded) return false;

    const current = editor.getMarkdown();
    let base: string;
    // 本次写入是否走了重锚分支（决定成功后是否清零连续计数）
    let reanchored = false;
    if (this.prefix === null) {
      // 无草稿：以当前内容整体为新锚前缀，直接写入（编辑器为空则 prefix 为 ""）
      this.prefix = trimTrailing(current);
      base = this.prefix;
    } else if (current.startsWith(this.prefix)) {
      // 正常路径：前缀完好，replace 前缀之后的内容为最新快照
      base = this.prefix;
    } else if (this.lastApplied && current.endsWith(this.lastApplied)) {
      // 剥段重锚：前缀区域被改动（如用户在暂存段之前补字），暂存段尾还在。
      // 剥掉暂存段后剩余部分作为新前缀 —— replace 不会丢失用户输入。
      this.prefix = trimTrailing(current.slice(0, current.length - this.lastApplied.length));
      this.reanchorCount++;
      reanchored = true;
      base = this.prefix;
    } else {
      // 用户删了暂存段 / 外部改动且暂存段尾已不在：以当前内容重锚后追加新快照
      //（追加是正确行为 —— 旧暂存段已不在框内，不能凭空 replace）
      this.prefix = trimTrailing(current);
      this.reanchorCount++;
      reanchored = true;
      base = this.prefix;
    }
    if (this.reanchorCount >= 3) {
      // 连续 3 次重锚（中间没有任何正常写入成功）说明锚定机制与环境对不上
      //（误判会反复追加/清用户文本），降级止损
      this.degraded = true;
      return false;
    }

    const next = base ? `${base}\n\n${text}` : text;
    editor.setMarkdown(next);
    // 回读校验（双侧 trim 尾部空白）：vditor setValue→getValue 会补尾换行（markdown 文档约定）、
    // 空行规整等无害序列化差异不应触发降级 —— 真机实测严格相等会导致首次写入即误判 drift。
    // 只有 trim 后仍不一致（真序列化损坏）才降级止损。
    if (trimTrailing(editor.getMarkdown()) !== trimTrailing(next)) {
      this.degraded = true;
      return false;
    }
    // 连续重锚语义：一次「非重锚」的成功写入证明锚定已恢复稳定，连续计数清零。
    // 重锚路径的成功写入不清零 —— 否则计数永远到不了 3，降级不可达；
    // 只有中间无正常写入打断的连续重锚才累计，用户间歇打字触发的合法重锚不会误降级。
    if (!reanchored) this.reanchorCount = 0;
    this.lastApplied = text;
    return true;
  }

  /**
   * 应用权威定稿。final 是真相：优先权威覆盖暂存段；前缀已破坏时回落追加或暂挂。
   * 返回是否已落入编辑器（暂挂返回 false）。
   */
  applyFinal(text: string): boolean {
    // 空文本（含纯空白，trim 后为空）→ 会话作废，不算写入
    if (!text.trim()) {
      this.clear();
      return false;
    }
    const editor = this.getEditor();
    if (!editor) {
      this.clear();
      return false;
    }
    // AI 预留：二期 LLM 润色在此钩子接入（partial 永远原始、final 可精修）
    const finalText = this.transformFinal(text.trim());
    const current = editor.getMarkdown();

    if (this.prefix !== null && current.startsWith(this.prefix)) {
      // 权威覆盖暂存段。不做 isEditing 守卫 —— 区域替换不碰用户光标区，
      // 且录音刚结束用户注意力回到文本；此刻不落，暂存段就一直挂在框里。
      const base = this.prefix;
      editor.setMarkdown(base ? `${base}\n\n${finalText}` : finalText);
      this.clear();
      return true;
    }

    // 前缀破坏 / 无草稿：
    if (editor.isEditing()) {
      // 用户正在打字：暂挂，等停歇后经 flushPendingFinal 落入（handleMarkdownChange 调用）
      this.pendingFinal = { text: finalText, at: this.now() };
      return false;
    }
    // 回落追加 —— 用户删过暂存段时追加是正确行为（旧段已不在框内，replace 无从谈起）
    editor.insertMarkdown(`${finalText}\n`);
    this.clear();
    return true;
  }

  /**
   * 冲刷暂挂定稿（Capture 在编辑器 change 事件调用 —— change 已 300ms 防抖，天然节流）。
   * 用户停歇（!isEditing）即落入编辑器；超过 5 秒仍未能落入则丢弃（strip 文本仍在，不丢内容）。
   * 返回是否本次实际落入编辑器（Capture 以此置 voiceContributed：暂挂落入的也是语音贡献）。
   */
  flushPendingFinal(): boolean {
    if (!this.pendingFinal) return false;
    if (this.now() - this.pendingFinal.at > 5000) {
      this.pendingFinal = null;
      return false;
    }
    const editor = this.getEditor();
    if (editor && !editor.isEditing()) {
      editor.insertMarkdown(`${this.pendingFinal.text}\n`);
      this.pendingFinal = null;
      return true;
    }
    return false;
  }

  /** 会话结束调用：重置全部状态。 */
  clear(): void {
    this.prefix = null;
    this.lastApplied = "";
    this.reanchorCount = 0;
    this.degraded = false;
    this.pendingFinal = null;
  }

  /** 是否存在未定稿的语音暂存锚点（用于诊断/测试）。 */
  hasDraft(): boolean {
    return this.prefix !== null;
  }
}
