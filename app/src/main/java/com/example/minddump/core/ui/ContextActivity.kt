package com.example.minddump.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** Walks [ContextWrapper] chain to find the hosting [Activity], if any. */
tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
