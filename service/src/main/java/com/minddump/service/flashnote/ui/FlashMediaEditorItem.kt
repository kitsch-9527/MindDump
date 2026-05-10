package com.minddump.service.flashnote.ui

data class FlashMediaEditorItem(
    val id: Long? = null,
    val tempRef: String? = null,
    val uri: String,
    val mimeType: String,
    val sortOrder: Int,
    val isPersisted: Boolean,
    val altText: String,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long? = null,
    val remotePath: String? = null,
)
