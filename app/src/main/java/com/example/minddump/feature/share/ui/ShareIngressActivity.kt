package com.example.minddump.feature.share.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.minddump.R
import com.example.minddump.di.AppModule
import com.example.minddump.feature.share.domain.SaveSharedPayloadUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Receives [Intent.ACTION_SEND] / [Intent.ACTION_SEND_MULTIPLE] and persists a capsule note.
 * UI is intentionally empty: finish after a short toast.
 */
class ShareIngressActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppModule.init(applicationContext)
        val incoming = intent
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                SaveSharedPayloadUseCase(AppModule.capsuleNoteGateway).execute(
                    this@ShareIngressActivity,
                    incoming,
                )
            }
            val messageRes = when {
                result.isSuccess -> R.string.share_ingress_saved
                result.exceptionOrNull()?.message == "share_empty_payload" ->
                    R.string.share_ingress_failed_empty
                else -> R.string.share_ingress_failed_save
            }
            Toast.makeText(
                this@ShareIngressActivity,
                getString(messageRes),
                Toast.LENGTH_SHORT,
            ).show()
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
