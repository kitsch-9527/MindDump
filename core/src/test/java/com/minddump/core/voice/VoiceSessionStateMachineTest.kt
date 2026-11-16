package com.minddump.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N2（17 号 M03 FSM · TDD）：语音会话状态机 —— 纯 JVM 状态转移与副作用。
 * 规则：R-04 全进程唯一会话（RECORDING/LATCHED 中 Start = 停旧起新）；
 *       FINALIZING 期间忽略 Start（定稿完成后再开新会话）；ERROR 任意态可达，Reset 回 IDLE。
 */
class VoiceSessionStateMachineTest {

    private fun fsm() = VoiceSessionStateMachine()

    // ── 主路径（17 §4.1 触发→保存链路） ─────────────────────────────────────

    @Test
    fun `idle start goes preparing with start recording side effect`() {
        val m = fsm()
        val effects = m.onEvent(VoiceSessionStateMachine.Event.Start)
        assertEquals(VoiceSessionStateMachine.State.PREPARING, m.state)
        assertTrue(VoiceSessionStateMachine.SideEffect.StartRecording in effects)
    }

    @Test
    fun `preparing engine ready goes recording`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        assertEquals(VoiceSessionStateMachine.State.RECORDING, m.state)
    }

    @Test
    fun `recording latch goes latched idempotently`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        m.onEvent(VoiceSessionStateMachine.Event.Latch)
        assertEquals(VoiceSessionStateMachine.State.RECORDING_LATCHED, m.state)
        // 已锁定再收到 Latch → 幂等
        m.onEvent(VoiceSessionStateMachine.Event.Latch)
        assertEquals(VoiceSessionStateMachine.State.RECORDING_LATCHED, m.state)
    }

    @Test
    fun `recording stop request goes finalizing then idle after finalized`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        val effects = m.onEvent(VoiceSessionStateMachine.Event.StopRequest)
        assertEquals(VoiceSessionStateMachine.State.FINALIZING, m.state)
        assertTrue(VoiceSessionStateMachine.SideEffect.StopRecording in effects)
        m.onEvent(VoiceSessionStateMachine.Event.Finalized)
        assertEquals(VoiceSessionStateMachine.State.IDLE, m.state)
    }

    // ── R-04 停旧起新 ────────────────────────────────────────────────────────

    @Test
    fun `start during recording finalizes old session and restarts`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        val effects = m.onEvent(VoiceSessionStateMachine.Event.Start)
        assertEquals(VoiceSessionStateMachine.State.PREPARING, m.state)
        assertTrue(VoiceSessionStateMachine.SideEffect.FinalizeOldSession in effects)
        assertTrue(VoiceSessionStateMachine.SideEffect.StartRecording in effects)
    }

    @Test
    fun `start during latched finalizes old session and restarts`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        m.onEvent(VoiceSessionStateMachine.Event.Latch)
        val effects = m.onEvent(VoiceSessionStateMachine.Event.Start)
        assertEquals(VoiceSessionStateMachine.State.PREPARING, m.state)
        assertTrue(VoiceSessionStateMachine.SideEffect.FinalizeOldSession in effects)
    }

    @Test
    fun `start during finalizing is ignored until finalized`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        m.onEvent(VoiceSessionStateMachine.Event.StopRequest)
        val effects = m.onEvent(VoiceSessionStateMachine.Event.Start)
        assertEquals(VoiceSessionStateMachine.State.FINALIZING, m.state)
        assertTrue(effects.isEmpty())
    }

    // ── 错误与边界 ──────────────────────────────────────────────────────────

    @Test
    fun `error from any state goes error then reset to idle`() {
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        m.onEvent(VoiceSessionStateMachine.Event.EngineReady)
        m.onEvent(VoiceSessionStateMachine.Event.Error)
        assertEquals(VoiceSessionStateMachine.State.ERROR, m.state)
        m.onEvent(VoiceSessionStateMachine.Event.Reset)
        assertEquals(VoiceSessionStateMachine.State.IDLE, m.state)
    }

    @Test
    fun `stop request while preparing goes finalizing directly`() {
        // 录音先于 UI：PREPARING 期间松手（极短按）也应可停止
        val m = fsm()
        m.onEvent(VoiceSessionStateMachine.Event.Start)
        val effects = m.onEvent(VoiceSessionStateMachine.Event.StopRequest)
        assertEquals(VoiceSessionStateMachine.State.FINALIZING, m.state)
        assertTrue(VoiceSessionStateMachine.SideEffect.StopRecording in effects)
    }
}
