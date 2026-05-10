package com.minddump.core.editor

interface CapsuleTypeDelegate {
    val options: List<CapsuleTypeOption>
    val selected: String
    fun onSelect(type: String)
}
