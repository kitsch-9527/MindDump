package com.example.minddump.app.navigation

/** Primary editor route for an existing capsule id. */
const val ROUTE_EDITOR = "editor/{noteId}?preview={preview}"

fun buildEditorRoute(noteId: Long, preview: Boolean = false): String =
    "editor/$noteId?preview=$preview"
