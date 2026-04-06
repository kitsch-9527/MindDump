package com.example.minddump.trigger.service

import android.content.Intent
import android.service.quicksettings.TileService
import com.example.minddump.MainActivity
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.TRIGGER_SOURCE_TILE
import java.util.UUID

class FallbackTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_TILE)
            putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
        }
        startActivityAndCollapse(intent)
    }
}
