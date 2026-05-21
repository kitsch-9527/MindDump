import { describe, it, expect, vi } from "vitest";
import PullToRefresh from "./PullToRefresh.svelte";

async function mount(props: Record<string, any> = {}) {
  const target = document.createElement("div");
  document.body.appendChild(target);
  const instance = new PullToRefresh({ target, props });
  await new Promise(r => setTimeout(r, 0));
  return { target, instance, destroy: () => { instance.$destroy(); target.remove(); } };
}

describe("PullToRefresh", () => {
  it("renders container div", async () => {
    const { target, destroy } = await mount({ onRefresh: async () => {} });
    expect(target.querySelector(".ptr-wrapper")).toBeTruthy();
    destroy();
  });

  it("indicator not rendered in idle state", async () => {
    const { target, destroy } = await mount({ onRefresh: async () => {} });
    expect(target.querySelector(".ptr-indicator")).toBeNull();
    destroy();
  });

  it("calls onRefresh when touch ends past threshold", async () => {
    const onRefresh = vi.fn().mockResolvedValue(undefined);
    const { target, destroy } = await mount({ onRefresh });

    const wrapper = target.querySelector(".ptr-wrapper")!;

    wrapper.dispatchEvent(new TouchEvent("touchstart", {
      bubbles: true,
      touches: [{ clientY: 100 }] as unknown as Touch[],
    }));

    wrapper.dispatchEvent(new TouchEvent("touchmove", {
      bubbles: true,
      touches: [{ clientY: 180 }] as unknown as Touch[], // 80px delta, > threshold
    }));

    wrapper.dispatchEvent(new TouchEvent("touchend", { bubbles: true }));

    expect(onRefresh).toHaveBeenCalledTimes(1);
    destroy();
  });

  it("does not call onRefresh when pull is below threshold", async () => {
    const onRefresh = vi.fn().mockResolvedValue(undefined);
    const { target, destroy } = await mount({ onRefresh });

    const wrapper = target.querySelector(".ptr-wrapper")!;

    wrapper.dispatchEvent(new TouchEvent("touchstart", {
      bubbles: true,
      touches: [{ clientY: 160 }] as unknown as Touch[],
    }));

    wrapper.dispatchEvent(new TouchEvent("touchmove", {
      bubbles: true,
      touches: [{ clientY: 180 }] as unknown as Touch[], // 20px delta, < threshold
    }));

    wrapper.dispatchEvent(new TouchEvent("touchend", { bubbles: true }));

    expect(onRefresh).not.toHaveBeenCalled();
    destroy();
  });
});
