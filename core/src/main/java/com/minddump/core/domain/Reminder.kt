package com.minddump.core.domain

data class Reminder(
    val id: Long = 0,
    val capsuleId: String,
    val remindAt: Long,
    val remindStatus: String,
    val createdAt: Long,
    val updatedAt: Long,
)
