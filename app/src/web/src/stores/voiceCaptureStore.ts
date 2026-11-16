import { writable } from "svelte/store";

export interface VoiceFinalPayload {
  text: string;
  traceId: string | null;
  /** 事件到达时间：Capture 可能晚于事件重放挂载，用时间窗避免消费过期文本。 */
  createdAt: number;
}

/**
 * 全局收口 voiceFinal：音量键语音可能在 WebView/Capture 就绪前结束，
 * 由 main.ts 统一写入，Capture 挂载后消费（避免事件重放早于页面订阅而丢失）。
 */
export const lastVoiceFinal = writable<VoiceFinalPayload | null>(null);
