package com.minddump.app.feature.share.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Placeholder activity for handling system share intents (SEND / SEND_MULTIPLE).
 *
 * This activity receives shared text and media from other apps and forwards
 * them to the main app for processing.
 *
 * TODO: Implement actual share ingestion logic (Task N).
 */
class ShareIngressActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Forward to MainActivity — share processing will be implemented later.
        val mainIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            // Propagate shared data via the intent
            val sendIntent = intent
            if (sendIntent?.action == Intent.ACTION_SEND) {
                sendIntent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                sendIntent.type?.let { type ->
                    putExtra("extra_mime_type", type)
                }
            } else if (sendIntent?.action == Intent.ACTION_SEND_MULTIPLE) {
                putExtra("extra_mime_type", sendIntent.type)
                sendIntent.getStringArrayListExtra(Intent.EXTRA_TEXT)?.let { list ->
                    putStringArrayListExtra(Intent.EXTRA_TEXT, list)
                }
            }
        }
        if (mainIntent != null) {
            startActivity(mainIntent)
        }
        finish()
    }
}
