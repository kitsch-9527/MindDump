package com.minddump.core.voice

/**
 * N2（17 号 M03 FSM · 纯 JVM 状态机）：语音会话生命周期 —— 无 Android 依赖，可单测。
 * 状态：IDLE → PREPARING → RECORDING ⇄ RECORDING_LATCHED → FINALIZING → IDLE；任意态 → ERROR。
 * 规则：
 *  - R-04 全进程唯一会话：RECORDING/LATCHED 中收到 Start = 停旧起新
 *    （副作用 [SideEffect.FinalizeOldSession] + [SideEffect.StartRecording]，进入 PREPARING）；
 *  - FINALIZING 期间忽略 Start（定稿完成 [Event.Finalized] 后才可开新会话）；
 *  - [Event.Error] 任意态可达；[Event.Reset] 仅从 ERROR 回 IDLE；
 *  - PREPARING 期间松手（StopRequest）可直接进入 FINALIZING（录音先于 UI 的极短按路径）。
 * 副作用由宿主（VoiceSessionManager / 服务层）执行，状态机只做纯转移。
 */
class VoiceSessionStateMachine(initial: State = State.IDLE) {

    enum class State {
        IDLE,
        PREPARING,
        RECORDING,
        RECORDING_LATCHED,
        FINALIZING,
        ERROR,
    }

    sealed class Event {
        /** 触发录音（音量键 T_trigger / 泡内 🎤 / 会议启动）。 */
        data object Start : Event()

        /** AudioRecord + 引擎就绪（录音先于 UI：先 Start 起麦，就绪后进 RECORDING）。 */
        data object EngineReady : Event()

        /** T_latch 达成（长震，锁定持续录音）。 */
        data object Latch : Event()

        /** 停止信号：松手未锁 / StopTap / 完成按钮。 */
        data object StopRequest : Event()

        /** 定稿 + WAV 落盘完成。 */
        data object Finalized : Event()

        /** 引擎/麦克/存储等异常。 */
        data object Error : Event()

        /** 错误确认（UI 点击重试/关闭）→ IDLE。 */
        data object Reset : Event()
    }

    sealed class SideEffect {
        /** 停旧起新：定稿当前旧会话（保留其产物）。 */
        data object FinalizeOldSession : SideEffect()

        /** 起麦克 + PCM 落盘（录音先于 UI）。 */
        data object StartRecording : SideEffect()

        /** 停止拾音（进入定稿前）。 */
        data object StopRecording : SideEffect()
    }

    var state: State = initial
        private set

    /**
     * 处理事件：返回需要宿主执行的副作用列表（可能为空）；同时推进内部状态。
     * 纯函数式语义：状态与转移表封闭在本类，宿主不得直接改写 state。
     */
    fun onEvent(event: Event): List<SideEffect> {
        val (next, effects) = transition(state, event)
        state = next
        return effects
    }

    private fun transition(
        current: State,
        event: Event,
    ): Pair<State, List<SideEffect>> =
        when (event) {
            is Event.Start ->
                when (current) {
                    State.IDLE -> State.PREPARING to listOf(SideEffect.StartRecording)
                    State.RECORDING, State.RECORDING_LATCHED ->
                        // R-04 停旧起新
                        State.PREPARING to listOf(SideEffect.FinalizeOldSession, SideEffect.StartRecording)
                    State.PREPARING, State.FINALIZING, State.ERROR -> current to emptyList()
                }
            is Event.EngineReady ->
                when (current) {
                    State.PREPARING -> State.RECORDING to emptyList()
                    else -> current to emptyList()
                }
            is Event.Latch ->
                when (current) {
                    State.RECORDING -> State.RECORDING_LATCHED to emptyList()
                    // 已锁定幂等；其余态忽略
                    else -> current to emptyList()
                }
            is Event.StopRequest ->
                when (current) {
                    State.PREPARING, State.RECORDING, State.RECORDING_LATCHED ->
                        State.FINALIZING to listOf(SideEffect.StopRecording)
                    else -> current to emptyList()
                }
            is Event.Finalized ->
                when (current) {
                    State.FINALIZING -> State.IDLE to emptyList()
                    else -> current to emptyList()
                }
            is Event.Error ->
                if (current == State.ERROR) current to emptyList() else State.ERROR to emptyList()
            is Event.Reset ->
                when (current) {
                    State.ERROR -> State.IDLE to emptyList()
                    else -> current to emptyList()
                }
        }
}
