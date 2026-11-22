/**
 * 15 §4.4 / D-11：类型语义单源 —— 色名英文永不上 UI，一律中文语义名 + token 色点。
 * 组件侧只允许经此模块取 label / colorVar / inkVar，禁止散落 hex 与英文色名。
 */

export interface CapsuleTypeMeta {
  value: "ALL" | "RED" | "ORANGE" | "YELLOW" | "GREEN" | "BLUE";
  label: string;
  colorVar: string;
  /** 选中态语义墨色（08 号 T1.8：浅/深两套由 token 层 --cap-*-ink 切换）。 */
  inkVar: string;
}

export const CAPSULE_TYPES: CapsuleTypeMeta[] = [
  { value: "ALL", label: "全部", colorVar: "var(--md-blue)", inkVar: "var(--cap-blue-ink)" },
  { value: "RED", label: "重要", colorVar: "var(--md-red)", inkVar: "var(--cap-red-ink)" },
  { value: "ORANGE", label: "待办", colorVar: "var(--md-orange)", inkVar: "var(--cap-orange-ink)" },
  { value: "YELLOW", label: "灵感", colorVar: "var(--md-yellow)", inkVar: "var(--cap-yellow-ink)" },
  { value: "GREEN", label: "会议", colorVar: "var(--md-green)", inkVar: "var(--cap-green-ink)" },
  { value: "BLUE", label: "笔记", colorVar: "var(--md-blue)", inkVar: "var(--cap-blue-ink)" },
];

const BY_VALUE = new Map(CAPSULE_TYPES.map((t) => [t.value, t]));

export function labelOf(type: string): string {
  return BY_VALUE.get(type as CapsuleTypeMeta["value"])?.label ?? "笔记";
}

export function colorVarOf(type: string): string {
  return BY_VALUE.get(type as CapsuleTypeMeta["value"])?.colorVar ?? "var(--md-blue)";
}

export function inkVarOf(type: string): string {
  return BY_VALUE.get(type as CapsuleTypeMeta["value"])?.inkVar ?? "var(--cap-blue-ink)";
}
