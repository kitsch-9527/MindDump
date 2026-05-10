package com.minddump.core.editor

interface MediaDelegate {
    val items: List<NoteImage>
    fun onPickImages()
    fun onTakePicture()
    fun onRemove(index: Int)
}
