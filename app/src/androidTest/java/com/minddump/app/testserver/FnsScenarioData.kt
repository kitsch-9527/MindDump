package com.minddump.app.testserver

object FnsScenarioData {

    /** Capsule 1: plain text memo */
    val capsule1Jot = """
        |---
        |type: memo
        |id: capsule-1
        |created: 2026-05-20T10:00:00Z
        |updated: 2026-05-20T10:00:00Z
        |---
        |测试胶囊 1 - 纯文本
    """.trimMargin()

    /** Capsule 2: todo type */
    val capsule2Jot = """
        |---
        |type: todo
        |id: capsule-2
        |created: 2026-05-20T11:00:00Z
        |updated: 2026-05-20T11:00:00Z
        |---
        |测试胶囊 2 - 带待办
        |- [ ] 待办项 A
        |- [x] 待办项 B
    """.trimMargin()

    /** Capsule 3: journal with image attachment reference */
    val capsule3Jot = """
        |---
        |type: journal
        |id: capsule-3
        |created: 2026-05-20T12:00:00Z
        |updated: 2026-05-20T12:00:00Z
        |images:
        |  - test-image.png
        |---
        |测试胶囊 3 - 带图片附件
    """.trimMargin()

    /** Server capsule IDs for PULL_THREE_CAPSULES scenario */
    val pullThreeCapsuleIds = listOf("capsule-1", "capsule-2", "capsule-3")

    fun jotForCapsuleId(id: String): String = when (id) {
        "capsule-1" -> capsule1Jot
        "capsule-2" -> capsule2Jot
        "capsule-3" -> capsule3Jot
        else -> capsule1Jot
    }

    val pullWithAttachmentCapsuleIds = listOf("capsule-3")
    val pushOneCapsuleId = "client-push-1"
    val bidirectionalServerIds = listOf("capsule-1", "capsule-2")
}
