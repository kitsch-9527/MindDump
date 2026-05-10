package com.minddump.core.sync.protocol

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * 32-bit string hash aligned with obsidian-fast-note-sync `hashContent` / FNS `EncodeHash32`:
 * iterate UTF-16 code units (`String` / JS `charCodeAt`), update
 * `hash = (hash shl 5) - hash + codeUnit` with signed 32-bit overflow, then return
 * the decimal string used on the wire.
 */
object FnsHash32 {
    fun hash(content: String): String = hashInt(content).toString()

    internal fun hashInt(content: String): Int {
        var hash = 0
        for (i in content.indices) {
            val codeUnit = content[i].code
            hash = (hash shl 5) - hash + codeUnit
        }
        return hash
    }
}

/** Vault-relative path fingerprint (same algorithm as [fnsContentHash], distinct name for call sites). */
fun fnsPathHash(path: String): String = FnsHash32.hash(path)

/** Note body fingerprint (same algorithm as [fnsPathHash], distinct name for call sites). */
fun fnsContentHash(content: String): String = FnsHash32.hash(content)

/** SHA-256 hex digest of a byte array. */
fun sha256HexOfBytes(data: ByteArray): String {
    val md = MessageDigest.getInstance("SHA-256")
    md.update(data)
    return md.digest().joinToString("") { b -> "%02x".format(b) }
}

/** SHA-256 hex digest of a file's contents. */
fun sha256HexOfFile(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    FileInputStream(file).use { ins ->
        val buf = ByteArray(8192)
        while (true) {
            val n = ins.read(buf)
            if (n == -1) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { b -> "%02x".format(b) }
}
