package com.example.minddump.feature.flashnote.ui

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.minddump.R
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.ui.theme.MindDumpTheme

/**
 * Full-screen overlay activity used when the volume-key path cannot show the side capsule
 * (for example pre-Android 11 or overlay attach failure). The primary path is the accessibility
 * overlay capsule on supported devices.
 */
class FlashNoteOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreenBehavior()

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
