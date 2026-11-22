package com.minddump.core.data

import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * 进程内 overlay 数据事件总线（23 号 §3.1/§4.1，同进程即时投递）。
 *
 * 发布方写库（事务提交后）→ app 进程内 MindDumpWebBridge 订阅 → `dataChanged{…}` 驱动 SPA 增量刷新。
 * extraBufferCapacity=8：无订阅者即丢弃（R7），SPA 重开由 Room 查询兜底。
 * 22 号（中转站）实施时在此追加 StagingChanged。
 */
object OverlayDataEvents {

    /**
     * 待办标记变化（23 号 W5；25 号 §6.6 改为携带实际改动的行）：
     * 载荷 = 本次变换改动的行（胶囊 + 序号 + 目标态 + 行文本），桥包装为 `dataChanged{reason:"todo"}`。
     */
    val todoChanged = MutableSharedFlow<List<TodoChange>>(extraBufferCapacity = 8)

    /**
     * 胶囊创建（24 号 §3.4，剪贴板一键落笔记 W8）：载荷 = 新建 capsuleIds。
     * bridge 包装为 `dataChanged{reason:"save"}`（**值域复用**，不新增 reason）。
     */
    val capsuleCreated = MutableSharedFlow<List<String>>(extraBufferCapacity = 8)
}
