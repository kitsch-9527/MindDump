package com.minddump.core.editor

interface TodoDelegate {
    val rows: List<TodoRow>
    fun onTextChange(index: Int, text: String)
    fun onToggle(index: Int)
    fun onRemove(index: Int)
    fun onAdd()
}
