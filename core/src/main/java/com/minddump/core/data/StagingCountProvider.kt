package com.minddump.core.data

/**
 * 中转站 staging 角标直查（23 号 §3.3，可降级）。
 *
 * v24 无 staging 表：查询抛错 → null → 面板不渲染角标（D4）；22 号落地后自动生效。
 * 查询本体由 DI 注入（Room rawQuery），本类只承载降级语义，纯 JVM 可测。
 */
class StagingCountProvider(private val query: () -> Int) {

    /** INBOX 计数；表缺失/DB 异常 → null。 */
    fun get(): Int? = try {
        query()
    } catch (e: Exception) {
        null
    }
}
