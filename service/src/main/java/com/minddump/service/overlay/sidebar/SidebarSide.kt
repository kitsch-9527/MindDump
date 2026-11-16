package com.minddump.service.overlay.sidebar

/** 把手/面板所在屏幕侧（21 号 §3.2）。 */
enum class SidebarSide {
    LEFT,
    RIGHT;

    companion object {
        fun from(raw: String?): SidebarSide = if (raw == "left") LEFT else RIGHT
    }
}
