import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// native.ts 顶层向 window 注入回调（node 测试环境无 window）——先 stub window 再动态 import。
// reason 契约（08 号 T1.1）：closeCaptureHost 增加 reason 参数，宿主据此触发保存成功触感。
interface RpcRequest {
  id: number;
  method: string;
  params: Record<string, unknown>;
}

let rpcCalls: RpcRequest[];

async function importNative(withBridge: boolean) {
  vi.resetModules();
  rpcCalls = [];
  const bridge = withBridge
    ? {
        rpc: (json: string) => {
          const req = JSON.parse(json) as RpcRequest;
          rpcCalls.push(req);
          const w = globalThis as any;
          w.window.__mdBridgeResult(req.id, JSON.stringify({ ok: true, result: {} }));
        },
      }
    : undefined;
  vi.stubGlobal("window", bridge ? { __mdBridge: bridge } : {});
  return await import("./native");
}

describe("Native.closeCaptureHost · reason 契约（08 号 T1.1）", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("保存关窗传 reason=saved（宿主据此触发 SAVE_SUCCESS 触感）", async () => {
    const { Native } = await importNative(true);
    await Native.closeCaptureHost({ reason: "saved" });

    expect(rpcCalls).toHaveLength(1);
    expect(rpcCalls[0].method).toBe("closeCaptureHost");
    expect(rpcCalls[0].params).toEqual({ reason: "saved" });
  });

  it("取消关窗显式传 reason=cancel", async () => {
    const { Native } = await importNative(true);
    await Native.closeCaptureHost({ reason: "cancel" });

    expect(rpcCalls[0].params).toEqual({ reason: "cancel" });
  });

  it("无参调用不带 reason（桥侧缺省 cancel，旧调用方语义不变）", async () => {
    const { Native } = await importNative(true);
    await Native.closeCaptureHost();

    expect(rpcCalls[0].params).toEqual({});
  });

  it("无桥环境（主界面误调/浏览器开发）Promise 拒绝而非静默", async () => {
    const { Native } = await importNative(false);
    await expect(Native.closeCaptureHost({ reason: "saved" })).rejects.toThrow();
    expect(rpcCalls).toHaveLength(0);
  });
});
