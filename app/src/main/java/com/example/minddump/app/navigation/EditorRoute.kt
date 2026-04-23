package com.example.minddump.app.navigation

/** Primary editor route for an existing capsule id. */
const val ROUTE_EDITOR = "editor/{noteId}"

fun buildEditorRoute(noteId: Long): String = "editor/$noteId"
