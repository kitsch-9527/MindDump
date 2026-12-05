package com.example.minddump.feature.editor.domain

import com.example.minddump.feature.capsule.domain.CapsuleMediaItem
import com.example.minddump.feature.capsule.domain.FlashCapsule
import com.example.minddump.feature.capsule.domain.TodoItem

data class LoadedDraftBundle(
    val capsule: FlashCapsule,
    val todos: List<TodoItem>,
    val media: List<CapsuleMediaItem>,
)
