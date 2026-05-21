export const PULL_THRESHOLD = 60;
export const MAX_PULL = 80;

export type PullState = "idle" | "pulling" | "threshold" | "loading";

export function calcDisplacement(startY: number, currentY: number): number {
  return Math.max(0, currentY - startY);
}

export function nextState(displacement: number, isLoading: boolean): PullState {
  if (isLoading) return "loading";
  if (displacement <= 0) return "idle";
  if (displacement >= PULL_THRESHOLD) return "threshold";
  return "pulling";
}
