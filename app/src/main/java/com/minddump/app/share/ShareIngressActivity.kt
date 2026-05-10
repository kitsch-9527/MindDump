package com.minddump.app.share

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.minddump.app.MainActivity
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ShareIngressActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShareIntent(intent)
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
        finish()
    }

    private fun handleShareIntent(intent: Intent?) {
        val forward = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("share_intent", intent?.action)
            intent?.let { putExtra("share_extras", it.extras) }
        }
        startActivity(forward)
    }
}
