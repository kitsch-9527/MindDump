/**
 * 15 §4.4 / D-11：类型语义单源 —— 色名英文永不上 UI，一律中文语义名 + token 色点。
 * 组件侧只允许经此模块取 label / colorVar，禁止散落 hex 与英文色名。
 */

export interface CapsuleTypeMeta {
  value: "ALL" | "RED" | "ORANGE" | "YELLOW" | "GREEN" | "BLUE";
  label: string;
  colorVar: string;
}

export const CAPSULE_TYPES: CapsuleTypeMeta[] = [
  { value: "ALL", label: "全部", colorVar: "var(--md-blue)" },
  { value: "RED", label: "重要", colorVar: "var(--md-red)" },
  { value: "ORANGE", label: "待办", colorVar: "var(--md-orange)" },
  { value: "YELLOW", label: "灵感", colorVar: "var(--md-yellow)" },
  { value: "GREEN", label: "会议", colorVar: "var(--md-green)" },
  { value: "BLUE", label: "笔记", colorVar: "var(--md-blue)" },
];

const BY_VALUE = new Map(CAPSULE_TYPES.map((t) => [t.value, t]));

export function labelOf(type: string): string {
  return BY_VALUE.get(type as CapsuleTypeMeta["value"])?.label ?? "笔记";
}

export function colorVarOf(type: string): string {
  return BY_VALUE.get(type as CapsuleTypeMeta["value"])?.colorVar ?? "var(--md-blue)";
}
