package com.minddump.service.sidebar

import java.util.Locale

internal sealed class PickerEntry(val sortKey: String) {
    data class LauncherActivity(
        val pkg: String,
        val cls: String,
        val label: String,
    ) : PickerEntry(label.lowercase(Locale.getDefault()))

    data class AppShortcut(
        val pkg: String,
        val shortcutId: String,
        val label: String,
        /** Null when [Intent.toUri] fails; launch via [android.content.pm.LauncherApps.startShortcut]. */
        val intentUri: String?,
    ) : PickerEntry(label.lowercase(Locale.getDefault()))
}
