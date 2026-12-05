package com.example.minddump.feature.share.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.example.minddump.feature.flashnote.ui.isPlausibleFlashMediaUri

internal data class ParsedShare(
    /** Markdown-capable body (standalone URLs become markdown links). */
    val markdownBody: String,
    val imageUris: List<Uri>,
)

/**
 * Normalizes [Intent.ACTION_SEND] / [Intent.ACTION_SEND_MULTIPLE] into a [ParsedShare].
 */
internal class ShareIntentParser(
    private val appContext: Context,
    private val imageOnlyPlaceholder: String,
) {

    fun parse(intent: Intent?): ParsedShare? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null

        val imageUris = collectImageUris(intent)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val body = ShareBodyFormatter.formatBody(
            subject = subject,
            text = text,
            imageCount = imageUris.size,
            imageOnlyPlaceholder = imageOnlyPlaceholder,
        )
        if (body.isBlank() && imageUris.isEmpty()) return null
        return ParsedShare(markdownBody = body, imageUris = imageUris)
    }

    private fun collectImageUris(intent: Intent): List<Uri> {
        val out = LinkedHashMap<String, Uri>()
        fun add(uri: Uri?) {
            if (uri == null) return
            if (!isPlausibleFlashMediaUri(uri.toString())) return
            if (!isLikelyImage(uri)) return
            out.putIfAbsent(uri.toString(), uri)
        }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(::add)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.forEach(::add)
            }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                add(clip.getItemAt(i).uri)
            }
        }
        return out.values.toList()
    }

    private fun isLikelyImage(uri: Uri): Boolean {
        val type = appContext.contentResolver.getType(uri)
        if (type?.startsWith("image/") == true) return true
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "content" && scheme != "file") return false
        val seg = uri.lastPathSegment ?: return false
        return seg.endsWith(".png", ignoreCase = true) ||
            seg.endsWith(".jpg", ignoreCase = true) ||
            seg.endsWith(".jpeg", ignoreCase = true) ||
            seg.endsWith(".webp", ignoreCase = true) ||
            seg.endsWith(".gif", ignoreCase = true)
    }
}
