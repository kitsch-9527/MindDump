package com.minddump.core.sync.core

/**
 * One Jot entry inside a day file (`###` block + metadata + body).
 * Time fields use [java.time.format.DateTimeFormatter] pattern `yyyy-MM-dd HH:mm:ss`.
 */
data class JotBlock(
    val id: String,
    val createdAt: String,
    val updatedAt: String,
    val date: String,
    val time: String,
    val content: String,
    val tags: List<String>,
    val source: String,
    val attachments: List<String>,
    val attachmentTypes: List<String>,
    val deleted: Boolean,
    val filePath: String,
)
