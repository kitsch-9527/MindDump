/**
 * 自绘工具栏命令驱动（08 号 T1.7 / 设计稿 §4.2 命令映射表）。
 *
 * vditor 3.10.4 无官方命令 API，本模块是唯一命令通道：
 * - 格式命令 → 隐藏命令按钮 `elements[name].children[0].dispatchEvent(CustomEvent("click"))`
 *   （MenuItem handler 不校验 isTrusted，与 vditor 自身热键路径同款触发；R4：升级需回归）；
 * - undo/redo → 公开属性 `vditor.undo.undo/redo` 直调；
 * - 激活/禁用态 → 只读隐藏按钮上的 `vditor-menu--current/--disabled` 镜像，不重造格式检测；
 * - 隐藏方式固定 `display:none`（`toolbarConfig.hide` 有 :hover 复原陷阱，见 R3）。
 *
 * 媒体/语音不经 vditor：gallery/camera/voice 由组件直调 pickMedia()/voiceHint。
 */

/** 自绘工具栏项定义（name = vditor elements key；非命令项 kind 区分）。 */
export interface ToolbarItemDef {
  name: string;
  /** command=隐藏按钮驱动；undo/redo=公开 API；gallery/camera/voice=组件直调。 */
  kind: "command" | "undo" | "redo" | "gallery" | "camera" | "voice";
  icon: string;
  label: string;
  /** true = 仅编辑页更多面板显示（语音追加；录入卡关闭）。 */
  editorOnly?: boolean;
}

const SVG = {
  // 命令项 = Lucide 风格细线条图标（24 viewBox / stroke 1.8 / round join），
  // 与系统图标语言一致（用户定案：细线替代实心）。
  undo: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 7v6h6"/><path d="M21 17a9 9 0 0 0-9-9 9 9 0 0 0-6 2.3L3 13"/></svg>',
  redo: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 7v6h-6"/><path d="M3 17a9 9 0 0 1 9-9 9 9 0 0 1 6 2.3L21 13"/></svg>',
  bold: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 4h8a4 4 0 0 1 0 8H6z"/><path d="M6 12h9a4 4 0 0 1 0 8H6z"/></svg>',
  italic: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><line x1="19" y1="4" x2="10" y2="4"/><line x1="14" y1="20" x2="5" y2="20"/><line x1="15" y1="4" x2="9" y2="20"/></svg>',
  strike: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M16 4H9a3 3 0 0 0-2.83 4"/><path d="M14 12a4 4 0 0 1 0 8H6"/><line x1="4" y1="12" x2="20" y2="12"/></svg>',
  list: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><line x1="8" y1="6" x2="21" y2="6"/><line x1="8" y1="12" x2="21" y2="12"/><line x1="8" y1="18" x2="21" y2="18"/><line x1="3" y1="6" x2="3.01" y2="6"/><line x1="3" y1="12" x2="3.01" y2="12"/><line x1="3" y1="18" x2="3.01" y2="18"/></svg>',
  "ordered-list": '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><line x1="10" y1="6" x2="21" y2="6"/><line x1="10" y1="12" x2="21" y2="12"/><line x1="10" y1="18" x2="21" y2="18"/><path d="M4 6h1v4"/><path d="M4 10h2"/><path d="M6 18H4c0-1 2-2 2-3s-1-1.5-2-1"/></svg>',
  check: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="18" height="18" rx="4"/><path d="m8.5 12 2.5 2.5L16.5 9"/></svg>',
  quote: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 21c3-1 5-3.5 5-8V5a1 1 0 0 0-1-1H4a1 1 0 0 0-1 1v7a1 1 0 0 0 1 1h4"/><path d="M15 21c3-1 5-3.5 5-8V5a1 1 0 0 0-1-1h-3a1 1 0 0 0-1 1v7a1 1 0 0 0 1 1h4"/></svg>',
  code: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="16 18 22 12 16 6"/><polyline points="8 6 2 12 8 18"/></svg>',
  gallery: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="9" cy="9" r="2"/><path d="m21 15-4.5-4.5L6 21"/></svg>',
  camera: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z"/><circle cx="12" cy="13" r="3.5"/></svg>',
  voice: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 10v1a7 7 0 0 0 14 0v-1"/><line x1="12" y1="18" x2="12" y2="22"/></svg>',
  more: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/></svg>',
};

function def(name: string, kind: ToolbarItemDef["kind"], label: string, editorOnly = false): ToolbarItemDef {
  return { name, kind, icon: SVG[name as keyof typeof SVG] ?? "", label, editorOnly };
}

/** 自绘主行 7 项（设计稿 §4.2）：撤销 重做 粗体 斜体 删除线 无序列表 勾选列表。 */
export const MAIN_TOOLBAR_ITEMS: ToolbarItemDef[] = [
  def("undo", "undo", "撤销"),
  def("redo", "redo", "重做"),
  def("bold", "command", "粗体"),
  def("italic", "command", "斜体"),
  def("strike", "command", "删除线"),
  def("list", "command", "无序列表"),
  def("check", "command", "勾选列表"),
];

/** 主行媒体组（用户定案：相册/拍照默认进命令栏，不再收进更多面板）。 */
export const MEDIA_BAR_ITEMS: ToolbarItemDef[] = [
  def("gallery", "gallery", "相册"),
  def("camera", "camera", "拍照"),
];

/** 更多面板项：有序列表 引用 代码（格式类）+ 语音（仅编辑页）。 */
export const MORE_PANEL_ITEMS: ToolbarItemDef[] = [
  def("ordered-list", "command", "有序列表"),
  def("quote", "command", "引用"),
  def("code", "command", "代码"),
  def("voice", "voice", "语音追加", true),
];

/**
 * vditor options.toolbar 定稿集（13 命令项）：保留全部命令项保证 `elements` 键齐全；
 * gallery/camera/voice 三项不再注册（更多面板直调）。按钮经 CSS display:none 隐藏。
 */
export function buildCommandToolbar(): any[] {
  return [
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
}

/** 隐藏命令按钮（toolbar item 的按钮 children[0]）；缺失返回 null。 */
function buttonOf(vditorLike: any, name: string): { button: any; internal: any } | null {
  const internal = vditorLike?.vditor;
  const item = internal?.toolbar?.elements?.[name];
  const button = item?.children?.[0];
  if (!internal || !button) return null;
  return { button, internal };
}

/**
 * 执行一条自绘工具栏命令（08 号 §3.6 命令流）。
 * @returns 目标存在且已触发 = true；vditor 未就绪/按钮缺失 = false。
 */
export function execCommand(vditorLike: any, name: string): boolean {
  const def = [...MAIN_TOOLBAR_ITEMS, ...MEDIA_BAR_ITEMS, ...MORE_PANEL_ITEMS].find((i) => i.name === name);
  if (!def) return false;
  if (def.kind === "undo" || def.kind === "redo") {
    const internal = vditorLike?.vditor;
    if (!internal?.undo) return false;
    if (def.kind === "undo") internal.undo.undo(internal);
    else internal.undo.redo(internal);
    return true;
  }
  if (def.kind === "command") {
    const target = buttonOf(vditorLike, name);
    if (!target) return false;
    target.button.dispatchEvent(new CustomEvent("click"));
    return true;
  }
  // gallery/camera/voice 不经 vditor —— 由组件接手
  return false;
}

/** 隐藏按钮上镜像的激活态（vditor-menu--current）。 */
export function isCommandActive(vditorLike: any, name: string): boolean {
  return buttonOf(vditorLike, name)?.button.classList.contains("vditor-menu--current") === true;
}

/** 隐藏按钮上镜像的禁用态（vditor-menu--disabled）。 */
export function isCommandDisabled(vditorLike: any, name: string): boolean {
  return buttonOf(vditorLike, name)?.button.classList.contains("vditor-menu--disabled") === true;
}
