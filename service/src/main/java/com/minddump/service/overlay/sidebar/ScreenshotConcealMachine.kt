package com.minddump.service.overlay.sidebar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** conceal 前的侧边栏可见组合快照（reveal 按此精确恢复）。 */
data class SidebarVisibilitySnapshot(
    val panelOpen: Boolean = false,
    val contentCollapsed: Boolean = false,
    val handleShown: Boolean = false,
)

/**
 * 截图避让状态机（27 号 §3.2 / Q17）：截屏瞬间侧边栏完全隐藏（面板+把手，非仅透明），
 * 截图回调后按 conceal 前快照恢复——截图产物里看不到任何侧边栏元素。
 *
 * 不变式：
 * - conceal 不重入：已隐藏时忽略并保留首张快照（重复 ✂/长按共用同一 conceal）。
 * - reveal 幂等：未隐藏时返回 null 且不触发副作用；失败路径 try/finally 复用同一调用。
 * 纯逻辑：窗口副作用经 [applyConcealed] 注入（true=隐藏 false=恢复），无 Android 依赖。
 */
class ScreenshotConcealMachine(
    private val applyConcealed: (Boolean) -> Unit,
) {
    private val _concealed = MutableStateFlow(false)
    val concealed: StateFlow<Boolean> = _concealed.asStateFlow()

    private val _snapshot = MutableStateFlow<SidebarVisibilitySnapshot?>(null)

    /** conceal 期间的快照；未隐藏时为 null。 */
    val currentSnapshot: SidebarVisibilitySnapshot? get() = _snapshot.value

    /** 隐藏并记录快照；已在隐藏中返回 false（快照不被覆盖）。 */
    fun conceal(visible: SidebarVisibilitySnapshot): Boolean {
        if (_concealed.value) return false
        _concealed.value = true
        _snapshot.value = visible
        applyConcealed(true)
        return true
    }

    /** 按快照恢复；未隐藏时为 no-op 并返回 null。 */
    fun reveal(): SidebarVisibilitySnapshot? {
        if (!_concealed.value) return null
        val restored = _snapshot.value
        _concealed.value = false
        _snapshot.value = null
        applyConcealed(false)
        return restored
    }
}
