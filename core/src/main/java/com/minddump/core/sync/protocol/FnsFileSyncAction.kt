package com.minddump.core.sync.protocol

/** FNS WebSocket action names for attachment / file sync (parallel to NoteSync). */
object FnsFileSyncAction {
    const val FILE_SYNC = "FileSync"
    const val FILE_UPLOAD_CHECK = "FileUploadCheck"
    const val FILE_DELETE = "FileDelete"
    const val FILE_CHUNK_DOWNLOAD = "FileChunkDownload"
    const val FILE_SYNC_UPDATE = "FileSyncUpdate"
    const val FILE_SYNC_DELETE = "FileSyncDelete"
    const val FILE_SYNC_RENAME = "FileSyncRename"
    const val FILE_SYNC_MTIME = "FileSyncMtime"
    const val FILE_SYNC_CHUNK_DOWNLOAD = "FileSyncChunkDownload"
    const val FILE_UPLOAD = "FileUpload"
    const val FILE_UPLOAD_ACK = "FileUploadAck"
    const val FILE_SYNC_END = "FileSyncEnd"
}
