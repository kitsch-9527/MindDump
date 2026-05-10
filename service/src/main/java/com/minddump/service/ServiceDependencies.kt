package com.minddump.service

import android.content.Context
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.local.MindDumpDatabase

object ServiceDependencies {
    lateinit var capsuleRepository: CapsuleRepository
        private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val appCtx = context.applicationContext
        val db = MindDumpDatabase.create(appCtx)
        capsuleRepository = CapsuleRepository(
            capsuleDao = db.flashCapsuleDao(),
            todoItemDao = db.todoItemDao(),
            mediaItemDao = db.capsuleMediaItemDao(),
            pendingRemoteDeletionDao = db.pendingRemoteDeletionDao(),
            appFilesDir = appCtx.filesDir,
        )
    }
}
