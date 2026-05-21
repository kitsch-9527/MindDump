export interface TouchHandlers {
  onStart: (e: TouchEvent) => void;
  onMove: (e: TouchEvent) => void;
  onEnd: (e: TouchEvent) => void;
}

const PASSIVE = { passive: true } as AddEventListenerOptions;

export function setupTouch(node: HTMLElement, handlers: TouchHandlers) {
  node.addEventListener("touchstart", handlers.onStart, PASSIVE);
  node.addEventListener("touchmove", handlers.onMove, PASSIVE);
  node.addEventListener("touchend", handlers.onEnd, PASSIVE);

  return {
    destroy() {
      node.removeEventListener("touchstart", handlers.onStart);
      node.removeEventListener("touchmove", handlers.onMove);
      node.removeEventListener("touchend", handlers.onEnd);
    },
  };
}

/** Identical to setupTouch — alias for semantic clarity in swipe-to-delete context */
export const setupSwipe = setupTouch;
