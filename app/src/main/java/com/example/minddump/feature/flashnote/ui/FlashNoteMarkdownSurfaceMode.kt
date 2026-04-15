package com.example.minddump.feature.flashnote.ui

/** Markdown 输入区：源码编辑（高亮）与只读预览（含图片渲染）。 */
enum class FlashNoteMarkdownSurfaceMode {
    EDIT,
    PREVIEW,
    ;

    companion object {
        fun fromNavArgument(raw: String?): FlashNoteMarkdownSurfaceMode =
            if (raw.equals("preview", ignoreCase = true)) PREVIEW else EDIT
    }
}
