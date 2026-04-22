package com.example.minddump.app.navigation

/** Primary editor route for an existing capsule id. */
const val ROUTE_EDITOR = "editor/{noteId}?markdownSurface={markdownSurface}"

fun buildEditorRoute(noteId: Long, markdownSurface: String = "edit"): String =
    "editor/$noteId?markdownSurface=$markdownSurface"
