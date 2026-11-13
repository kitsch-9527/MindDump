package com.minddump.app.ui.fold

import android.app.Activity
import android.graphics.Rect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 四姿态枚举（16 号 §1，全模块唯一姿态真相）。 */
enum class Posture {
    /** P1 外屏竖屏（合上 / 非折叠窗口）。 */
    COVER,

    /** P2 内屏展开·竖持（FLAT + VERTICAL fold）。 */
    FLAT_PORTRAIT,

    /** P3 内屏展开·横持（FLAT + HORIZONTAL fold）。 */
    FLAT_LANDSCAPE,

    /** P4 悬停模式（HALF_OPENED + HORIZONTAL fold）：上屏数据 / 下屏控制。 */
    HOVER,
}

data class FoldPosture(
    val posture: Posture,
    /** 铰链位置（P4 时为水平分隔线；P2 为竖线；null = 无折叠特征）。 */
    val hingeBoundsPx: Rect? = null,
)

/**
 * PostureBus（16 号 §2，M17）：进程单例姿态总线。
 *
 * - 由**有 Activity 上下文的组件**喂入（MainActivity / CaptureHostActivity）：
 *   `WindowInfoTracker.windowLayoutInfo(activity)` collect → 解析 FoldingFeature → 写入。
 * - 无障碍悬浮层（把手/浮层/便签）一律从本总线**读**，不自行注册。
 * - 无 Activity 活跃时的 metrics 兜底：current vs maximum 高度差 ≥40% 且宽>高 → HOVER。
 * - 姿态变化沿触发（E-7）：消费方（布局分支）自行 distinct，不在此去抖。
 *
 * 注意：当前位于 app 模块（集成期决定）；TA 架构任务将下沉 core/ui 供 service 悬浮层读取。
 */
object PostureBus {
    private val _state = MutableStateFlow(FoldPosture(Posture.COVER, null))
    val state: StateFlow<FoldPosture> = _state.asStateFlow()

    private val activeSources = ConcurrentHashMap<String, Boolean>()

    val current: FoldPosture get() = _state.value

    /** 判定规则（16 号 §2）：纯函数（字符串枚举），便于 L1 单测。 */
    internal fun derivePosturePure(foldState: String, orientation: String): Posture =
        when {
            foldState == "HALF_OPENED" && orientation == "HORIZONTAL" -> Posture.HOVER
            foldState == "FLAT" && orientation == "HORIZONTAL" -> Posture.FLAT_LANDSCAPE
            foldState == "FLAT" && orientation == "VERTICAL" -> Posture.FLAT_PORTRAIT
            else -> Posture.COVER
        }

    /** 判定规则（16 号 §2）：FoldingFeature → FoldPosture。 */
    fun derivePosture(foldingFeature: FoldingFeature?): FoldPosture {
        if (foldingFeature == null) return FoldPosture(Posture.COVER, null)
        val hinge = foldingFeature.bounds
        val posture = derivePosturePure(
            foldState = foldingFeature.state.toString(),
            orientation = foldingFeature.orientation.toString(),
        )
        return if (posture == Posture.COVER) FoldPosture(Posture.COVER, null) else FoldPosture(posture, hinge)
    }

    /** metrics 兜底（无 Activity 场景 / WindowLayoutInfo 不可用）。 */
    fun derivePostureFromMetrics(
        currentWidth: Int,
        currentHeight: Int,
        maximumWidth: Int,
        maximumHeight: Int,
    ): Posture {
        if (maximumHeight <= 0 || maximumWidth <= 0) return Posture.COVER
        val heightShrunk = currentHeight <= maximumHeight * 0.6
        val landscapeLike = currentWidth > currentHeight
        return if (heightShrunk && landscapeLike) Posture.HOVER else Posture.COVER
    }

    /** Activity 喂入（调用方持有返回的 Job/生命周期）。 */
    fun updateFromWindowLayout(foldingFeature: FoldingFeature?, source: String) {
        activeSources[source] = true
        _state.value = derivePosture(foldingFeature)
    }

    fun updateFromMetrics(
        currentWidth: Int,
        currentHeight: Int,
        maximumWidth: Int,
        maximumHeight: Int,
    ) {
        // 仅在没有任何 Activity 源活跃时才兜底（Activity 喂入优先）
        if (activeSources.isEmpty()) {
            _state.value = FoldPosture(
                derivePostureFromMetrics(currentWidth, currentHeight, maximumWidth, maximumHeight),
                null,
            )
        }
    }

    /** Activity onDestroy / onStop 时移除来源，交回 metrics 兜底。 */
    fun removeSource(source: String) {
        activeSources.remove(source)
        if (activeSources.isEmpty()) {
            _state.value = FoldPosture(Posture.COVER, null)
        }
    }

    /**
     * 挂到 Activity 生命周期：STARTED 后 collect WindowLayoutInfo 喂入总线，
     * STOPPED 时移除来源。返回 LifecycleEventObserver（调用方加到 lifecycle）。
     */
    fun attach(activity: Activity, source: String): LifecycleEventObserver {
        var feedJob: Job? = null
        return LifecycleEventObserver { lifecycleOwner, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (feedJob == null) {
                        feedJob = MainScope().launch {
                            WindowInfoTracker.getOrCreate(activity)
                                .windowLayoutInfo(activity)
                                .collect { layoutInfo ->
                                    updateFromWindowLayout(
                                        layoutInfo.displayFeatures
                                            .filterIsInstance<FoldingFeature>()
                                            .firstOrNull(),
                                        source,
                                    )
                                }
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    feedJob?.cancel()
                    feedJob = null
                    removeSource(source)
                }
                else -> Unit
            }
        }
    }
}
