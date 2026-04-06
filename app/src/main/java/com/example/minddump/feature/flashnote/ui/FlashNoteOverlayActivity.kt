package com.example.minddump.feature.flashnote.ui

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.minddump.R
import com.example.minddump.app.navigation.EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.ui.theme.MindDumpTheme

/**
 * Translucent activity that presents [FlashNoteScreen] over the current task (same UI as the
 * volume-key quick-capture path). Used for triggers and for the settings "test floating input" action.
 */
class FlashNoteOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreenBehavior()

        if (intent?.getBooleanExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, false) == true) {
            Toast.makeText(
                this,
                getString(R.string.capsule_overlay_attach_failed),
                Toast.LENGTH_SHORT
            ).show()
        }

        val sourceLabel = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: "volume_key"
        setContent {
            MindDumpTheme {
                FlashNoteScreen(
                    sourceLabel = sourceLabel,
                    isOverlay = true,
                    onCancel = { finish() },
                    onSave = {
                        Toast.makeText(
                            this,
                            getString(R.string.flash_note_saved_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                )
            }
        }
    }

    private fun configureLockscreenBehavior() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
    }
}
