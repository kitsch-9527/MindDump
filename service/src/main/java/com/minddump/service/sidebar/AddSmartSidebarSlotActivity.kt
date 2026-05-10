package com.minddump.service.sidebar

import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * Picker grouped into: launcher apps; pinned + dynamic shortcuts ([ShortcutManager] /
 * [LauncherApps]); static manifest shortcuts (XML via [ManifestShortcutScanner], then manifest
 * shortcuts from the system APIs when available).
 */
class AddSmartSidebarSlotActivity : ComponentActivity() {
    private val slotStore by lazy { SmartSidebarSlotStore(this) }

    private sealed class PickerUiRow {
        data class SectionHeader(val title: String) : PickerUiRow()
        data class Pickable(val entry: PickerEntry) : PickerUiRow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        val root = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        val progress = ProgressBar(this).apply { isIndeterminate = true }
        root.addView(
            progress,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )
        setContentView(root)

        lifecycleScope.launch {
            val sections = buildPickerSections()
            val collator = Collator.getInstance()
            val sortedApps = sections.apps.sortedWith(compareBy(collator) { it.sortKey })
            val sortedLive = sections.dynamicOrPinned.sortedWith(compareBy(collator) { it.sortKey })
            val sortedStatic = sections.manifestStatic.sortedWith(compareBy(collator) { it.sortKey })

            val rows = buildList {
                if (sortedApps.isNotEmpty()) {
                    add(PickerUiRow.SectionHeader(SECTION_APPS))
                    sortedApps.forEach { add(PickerUiRow.Pickable(it)) }
                }
                if (sortedLive.isNotEmpty()) {
                    add(PickerUiRow.SectionHeader(SECTION_DYNAMIC_PINNED))
                    sortedLive.forEach { add(PickerUiRow.Pickable(it)) }
                }
                if (sortedStatic.isNotEmpty()) {
                    add(PickerUiRow.SectionHeader(SECTION_MANIFEST_STATIC))
                    sortedStatic.forEach { add(PickerUiRow.Pickable(it)) }
                }
            }

            val listView = ListView(this@AddSmartSidebarSlotActivity).apply {
                dividerHeight = 1
                isTextFilterEnabled = false
            }
            listView.adapter = SidebarPickerAdapter(rows)
            listView.onItemClickListener = AdapterView.OnItemClickListener { _, _, position, _ ->
                when (val row = rows[position]) {
                    is PickerUiRow.SectionHeader -> Unit
                    is PickerUiRow.Pickable -> {
                        val slot = when (val picked = row.entry) {
                            is PickerEntry.LauncherActivity ->
                                SmartSidebarSlot(
                                    packageName = picked.pkg,
                                    className = picked.cls,
                                    label = picked.label,
                                )
                            is PickerEntry.AppShortcut ->
                                SmartSidebarSlot(
                                    packageName = picked.pkg,
                                    className = null,
                                    label = picked.label,
                                    shortcutId = picked.shortcutId,
                                    shortcutIntentUri = picked.intentUri,
                                )
                        }
                        lifecycleScope.launch {
                            persistAndFinish(slot)
                        }
                    }
                }
            }
            root.removeAllViews()
            if (rows.isEmpty()) {
                val empty = TextView(this@AddSmartSidebarSlotActivity).apply {
                    text = PICKER_EMPTY
                    setPadding(48, 48, 48, 48)
                }
                root.addView(
                    empty,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
            } else {
                root.addView(
                    listView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        }
    }

    private inner class SidebarPickerAdapter(
        private val rows: List<PickerUiRow>,
    ) : BaseAdapter() {
        override fun getCount(): Int = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun areAllItemsEnabled(): Boolean = false
        override fun isEnabled(position: Int): Boolean = rows[position] is PickerUiRow.Pickable

        override fun getViewTypeCount(): Int = 2
        override fun getItemViewType(position: Int): Int =
            if (rows[position] is PickerUiRow.SectionHeader) 0 else 1

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = rows[position]
            return when (row) {
                is PickerUiRow.SectionHeader -> {
                    val v = (convertView as? TextView) ?: TextView(this@AddSmartSidebarSlotActivity).apply {
                        setPadding(48, 28, 48, 8)
                        TextViewCompat.setTextAppearance(this, android.R.style.TextAppearance_Material_Subhead)
                        setTypeface(null, Typeface.BOLD)
                    }
                    v.text = row.title
                    v
                }
                is PickerUiRow.Pickable -> {
                    val v = (convertView as? TextView) ?: TextView(this@AddSmartSidebarSlotActivity).apply {
                        setPadding(48, 16, 48, 16)
                        TextViewCompat.setTextAppearance(this, android.R.style.TextAppearance_Material_Subhead)
                    }
                    v.text = formatPickerLine(row.entry)
                    v
                }
            }
        }
    }

    private fun formatPickerLine(entry: PickerEntry): String = when (entry) {
        is PickerEntry.LauncherActivity ->
            PICKER_ROW_APP_FORMAT.format(entry.label)
        is PickerEntry.AppShortcut ->
            PICKER_ROW_SHORTCUT_FORMAT.format(entry.label)
    }

    private suspend fun persistAndFinish(slot: SmartSidebarSlot) {
        val outcome = withContext(Dispatchers.IO) {
            slotStore.tryAppend(slot)
        }
        when (outcome) {
            SmartSidebarSlotAppendResult.Added -> Unit
            SmartSidebarSlotAppendResult.Duplicate ->
                Toast.makeText(this@AddSmartSidebarSlotActivity, SLOT_DUPLICATE_TOAST, Toast.LENGTH_SHORT).show()
            SmartSidebarSlotAppendResult.MaxSlots ->
                Toast.makeText(this@AddSmartSidebarSlotActivity, SLOT_MAX_TOAST, Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private data class PickerSections(
        val apps: List<PickerEntry.LauncherActivity>,
        val dynamicOrPinned: List<PickerEntry.AppShortcut>,
        val manifestStatic: List<PickerEntry.AppShortcut>,
    )

    private suspend fun buildPickerSections(): PickerSections {
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolves = withContext(Dispatchers.Default) {
            queryLauncherActivities(pm, launcherIntent)
        }

        val apps = ArrayList<PickerEntry.LauncherActivity>()
        for (ri in resolves) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            val cls = ai.name ?: continue
            if (!ai.enabled || !ai.applicationInfo.enabled) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrElse { pkg }
            apps.add(PickerEntry.LauncherActivity(pkg = pkg, cls = cls, label = label))
        }

        val cat1 = LinkedHashMap<String, PickerEntry.AppShortcut>()
        val cat2 = LinkedHashMap<String, PickerEntry.AppShortcut>()
        if (Build.VERSION.SDK_INT >= 25) {
            withContext(Dispatchers.Main) {
                collectLocalDynamicPinned(pm, cat1)
                mergeOwnPackageShortcutsFromLauncherApps(pm, cat1, cat2)
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            withContext(Dispatchers.Main) {
                collectForeignDynamicPinned(resolves, pm, cat1)
            }
        }
        val cat1Keys = cat1.keys.toMutableSet()

        val scannerOut = LinkedHashMap<String, PickerEntry>()
        val seenForScanner = (cat1Keys + cat2.keys).toMutableSet()
        withContext(Dispatchers.Main) {
            ManifestShortcutScanner.addManifestShortcuts(pm, resolves, scannerOut, seenForScanner)
            ManifestShortcutScanner.addManifestShortcutsForPackage(pm, packageName, scannerOut, seenForScanner)
        }
        for ((key, pe) in scannerOut) {
            if (pe is PickerEntry.AppShortcut) {
                cat2[key] = pe
            }
        }
        if (Build.VERSION.SDK_INT >= 25) {
            withContext(Dispatchers.Main) {
                collectLocalManifestStatic(pm, cat1Keys, cat2)
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            withContext(Dispatchers.Main) {
                collectForeignManifestStatic(resolves, pm, cat1Keys, cat2)
            }
        }

        return PickerSections(
            apps = apps,
            dynamicOrPinned = cat1.values.toList(),
            manifestStatic = cat2.values.toList(),
        )
    }

    private fun queryLauncherActivities(pm: PackageManager, launcherIntent: Intent): List<ResolveInfo> {
        return if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }

    private fun collectLocalDynamicPinned(
        pm: PackageManager,
        out: MutableMap<String, PickerEntry.AppShortcut>,
    ) {
        val sm = getSystemService(ShortcutManager::class.java) ?: return
        val merged = LinkedHashMap<String, ShortcutInfo>()
        sm.dynamicShortcuts?.filter { it.isEnabled }?.forEach { merged[it.id] = it }
        sm.pinnedShortcuts?.filter { it.isEnabled }?.forEach { merged[it.id] = it }
        val myPkg = packageName
        for ((id, si) in merged) {
            val key = "sc:$myPkg:$id"
            out[key] = PickerEntry.AppShortcut(myPkg, id, shortcutLabel(pm, myPkg, si), shortcutToIntentUri(si))
        }
    }

    private fun mergeOwnPackageShortcutsFromLauncherApps(
        pm: PackageManager,
        cat1: MutableMap<String, PickerEntry.AppShortcut>,
        cat2: MutableMap<String, PickerEntry.AppShortcut>,
    ) {
        if (Build.VERSION.SDK_INT < 25) return
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return
        val myPkg = packageName
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(myPkg)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        }
        val list = try {
            launcherApps.getShortcuts(query, Process.myUserHandle())
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        } ?: return

        for (si in list) {
            if (!si.isEnabled) continue
            if (!si.isPinned && !si.isDynamic) continue
            val id = si.id
            val key = "sc:$myPkg:$id"
            cat1[key] = PickerEntry.AppShortcut(myPkg, id, shortcutLabel(pm, myPkg, si), shortcutToIntentUri(si))
        }
        for (si in list) {
            if (!si.isEnabled) continue
            if (si.isPinned || si.isDynamic) continue
            val id = si.id
            val key = "sc:$myPkg:$id"
            if (key in cat1) continue
            cat2[key] = PickerEntry.AppShortcut(myPkg, id, shortcutLabel(pm, myPkg, si), shortcutToIntentUri(si))
        }
    }

    private fun collectForeignDynamicPinned(
        resolves: List<ResolveInfo>,
        pm: PackageManager,
        out: MutableMap<String, PickerEntry.AppShortcut>,
    ) {
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return
        val myPkg = packageName
        val flags =
            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        val user = Process.myUserHandle()
        val packages = resolves.mapNotNull { it.activityInfo?.packageName }.toSet() - myPkg
        for (pkg in packages) {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(pkg)
                setQueryFlags(flags)
            }
            val list = try {
                launcherApps.getShortcuts(query, user)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            } ?: continue
            for (si in list) {
                if (!si.isEnabled) continue
                if (!si.isPinned && !si.isDynamic) continue
                val id = si.id
                val key = "sc:$pkg:$id"
                out[key] = PickerEntry.AppShortcut(pkg, id, shortcutLabel(pm, pkg, si), shortcutToIntentUri(si))
            }
        }
    }

    private fun collectLocalManifestStatic(
        pm: PackageManager,
        cat1Keys: Set<String>,
        cat2: MutableMap<String, PickerEntry.AppShortcut>,
    ) {
        val sm = getSystemService(ShortcutManager::class.java) ?: return
        val myPkg = packageName
        sm.manifestShortcuts?.filter { it.isEnabled && !it.isPinned && !it.isDynamic }?.forEach { si ->
            val id = si.id
            val key = "sc:$myPkg:$id"
            if (key in cat1Keys || key in cat2) return@forEach
            cat2[key] = PickerEntry.AppShortcut(myPkg, id, shortcutLabel(pm, myPkg, si), shortcutToIntentUri(si))
        }
    }

    private fun collectForeignManifestStatic(
        resolves: List<ResolveInfo>,
        pm: PackageManager,
        cat1Keys: Set<String>,
        cat2: MutableMap<String, PickerEntry.AppShortcut>,
    ) {
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return
        val myPkg = packageName
        val flags =
            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        val user = Process.myUserHandle()
        val packages = resolves.mapNotNull { it.activityInfo?.packageName }.toSet() - myPkg
        for (pkg in packages) {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(pkg)
                setQueryFlags(flags)
            }
            val list = try {
                launcherApps.getShortcuts(query, user)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            } ?: continue
            for (si in list) {
                if (!si.isEnabled) continue
                if (!si.isStaticManifestOnly()) continue
                val id = si.id
                val key = "sc:$pkg:$id"
                if (key in cat1Keys || key in cat2) continue
                cat2[key] = PickerEntry.AppShortcut(pkg, id, shortcutLabel(pm, pkg, si), shortcutToIntentUri(si))
            }
        }
    }

    private fun shortcutLabel(pm: PackageManager, pkg: String, si: ShortcutInfo): String =
        si.shortLabel?.toString()?.trim().orEmpty()
            .ifEmpty { si.longLabel?.toString()?.trim().orEmpty() }
            .ifEmpty {
                runCatching {
                    pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
                }.getOrElse { pkg }
            }

    private fun ShortcutInfo.isStaticManifestOnly(): Boolean {
        if (!isEnabled) return false
        if (isPinned || isDynamic) return false
        return if (Build.VERSION.SDK_INT >= 29) {
            isDeclaredInManifest
        } else {
            true
        }
    }

    private fun shortcutToIntentUri(si: ShortcutInfo): String? {
        val intentsList = buildList {
            val arr = si.intents
            if (arr != null && arr.isNotEmpty()) {
                for (i in arr) add(i)
            } else {
                @Suppress("DEPRECATION")
                val single = si.intent
                if (single != null) add(single)
            }
        }
        if (intentsList.isEmpty()) return null
        val launch = intentsList.last()
        val flagsFull = Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME
        return try {
            launch.toUri(flagsFull)
        } catch (_: Exception) {
            try {
                launch.toUri(Intent.URI_INTENT_SCHEME)
            } catch (_: Exception) {
                null
            }
        }
    }

    companion object {
        private const val SECTION_APPS = "应用"
        private const val SECTION_DYNAMIC_PINNED = "快捷方式"
        private const val SECTION_MANIFEST_STATIC = "更多快捷方式"
        private const val PICKER_ROW_APP_FORMAT = "📱 %s"
        private const val PICKER_ROW_SHORTCUT_FORMAT = "🔗 %s"
        private const val PICKER_EMPTY = "暂无可添加的项目"
        private const val SLOT_DUPLICATE_TOAST = "已存在"
        private const val SLOT_MAX_TOAST = "已达到最大数量（8个）"
    }
}
