package com.minddump.service.sidebar

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.XmlResourceParser
import android.net.Uri
import android.os.Build
import org.xmlpull.v1.XmlPullParser

/**
 * Reads static app shortcuts from the publisher manifest (`android.app.shortcuts` meta-data on a
 * launcher activity -> `res/xml/...`). This does not require default-launcher privileges, unlike
 * [android.content.pm.LauncherApps.getShortcuts].
 */
internal object ManifestShortcutScanner {

    private const val NS_ANDROID = "http://schemas.android.com/apk/res/android"
    private const val META_APP_SHORTCUTS = "android.app.shortcuts"

    private data class ShortcutParseResult(
        val id: String,
        val label: String,
        val launchIntent: Intent,
    )

    /**
     * Ensures shortcuts for [packageName] are parsed from manifest XML even when that package is
     * missing from a global MAIN/LAUNCHER [ResolveInfo] list (visibility / ordering edge cases).
     */
    fun addManifestShortcutsForPackage(
        pm: PackageManager,
        packageName: String,
        out: MutableMap<String, PickerEntry>,
        seenShortcutKeys: MutableSet<String>,
    ) {
        if (Build.VERSION.SDK_INT < 25) return
        val launcherIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(packageName)
        val resolvesForPkg = queryLauncherActivities(pm, launcherIntent)
        ingestFromLauncherActivityResolves(pm, resolvesForPkg, out, seenShortcutKeys)
        ingestFromApplicationShortcutMeta(pm, packageName, out, seenShortcutKeys)
    }

    fun addManifestShortcuts(
        pm: PackageManager,
        resolves: List<ResolveInfo>,
        out: MutableMap<String, PickerEntry>,
        seenShortcutKeys: MutableSet<String>,
    ) {
        if (Build.VERSION.SDK_INT < 25) return
        ingestFromLauncherActivityResolves(pm, resolves, out, seenShortcutKeys)
        val uniquePkgs = resolves.mapNotNull { it.activityInfo?.packageName }.distinct()
        for (pkg in uniquePkgs) {
            ingestFromApplicationShortcutMeta(pm, pkg, out, seenShortcutKeys)
        }
    }

    private fun ingestFromLauncherActivityResolves(
        pm: PackageManager,
        resolves: List<ResolveInfo>,
        out: MutableMap<String, PickerEntry>,
        seenShortcutKeys: MutableSet<String>,
    ) {
        val seenActivity = HashSet<String>()
        for (ri in resolves) {
            val riAi = ri.activityInfo ?: continue
            val pkg = riAi.packageName ?: continue
            val cls = riAi.name ?: continue
            val actKey = "$pkg/$cls"
            if (!seenActivity.add(actKey)) continue
            val activityInfo = try {
                pm.getActivityInfo(ComponentName(pkg, cls), PackageManager.GET_META_DATA)
            } catch (_: Exception) {
                continue
            }
            val meta = activityInfo.metaData ?: continue
            if (!meta.containsKey(META_APP_SHORTCUTS)) continue
            val xmlResId = meta.getInt(META_APP_SHORTCUTS, 0)
            if (xmlResId == 0) continue
            val parsed = runCatching {
                parseShortcutsXml(pm, pkg, activityInfo.applicationInfo, xmlResId)
            }.getOrElse { emptyList() }
            for (sc in parsed) {
                val key = "sc:$pkg:${sc.id}"
                if (!seenShortcutKeys.add(key)) continue
                val uri = intentToPersistableUri(sc.launchIntent)
                out[key] = PickerEntry.AppShortcut(pkg, sc.id, sc.label, uri)
            }
        }
    }

    private fun ingestFromApplicationShortcutMeta(
        pm: PackageManager,
        pkg: String,
        out: MutableMap<String, PickerEntry>,
        seenShortcutKeys: MutableSet<String>,
    ) {
        val appInfo = try {
            pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
        } catch (_: Exception) {
            return
        }
        val meta = appInfo.metaData ?: return
        if (!meta.containsKey(META_APP_SHORTCUTS)) return
        val xmlResId = meta.getInt(META_APP_SHORTCUTS, 0)
        if (xmlResId == 0) return
        val parsed = runCatching {
            parseShortcutsXml(pm, pkg, appInfo, xmlResId)
        }.getOrElse { emptyList() }
        for (sc in parsed) {
            val key = "sc:$pkg:${sc.id}"
            if (!seenShortcutKeys.add(key)) continue
            val uri = intentToPersistableUri(sc.launchIntent)
            out[key] = PickerEntry.AppShortcut(pkg, sc.id, sc.label, uri)
        }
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

    private fun parseShortcutsXml(
        pm: PackageManager,
        packageName: String,
        appInfo: android.content.pm.ApplicationInfo,
        xmlResId: Int,
    ): List<ShortcutParseResult> {
        val parser = pm.getXml(packageName, xmlResId, appInfo) ?: return emptyList()
        return try {
            val res = try {
                pm.getResourcesForApplication(appInfo)
            } catch (_: Exception) {
                return emptyList()
            }
            val out = mutableListOf<ShortcutParseResult>()
            var event = parser.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "shortcut") {
                    val parsed = parseShortcutElement(parser, packageName, res)
                    if (parsed != null) out.add(parsed)
                }
                event = parser.next()
            }
            out
        } finally {
            parser.close()
        }
    }

    private fun parseShortcutElement(
        parser: XmlResourceParser,
        packageName: String,
        res: android.content.res.Resources,
    ): ShortcutParseResult? {
        val id = parser.getAttributeValue(NS_ANDROID, "shortcutId")?.trim().orEmpty()
        if (id.isEmpty()) return null
        val enabled = parser.getAttributeBooleanValue(NS_ANDROID, "enabled", true)
        if (!enabled) {
            consumeUntilEnd(parser, "shortcut")
            return null
        }
        val shortLabel = readLabel(parser, res, "shortcutShortLabel")
        val longLabel = readLabel(parser, res, "shortcutLongLabel")
        val intents = mutableListOf<Intent>()
        val depth = parser.depth
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && parser.name == "shortcut" && parser.depth == depth) {
                break
            }
            if (event == XmlPullParser.START_TAG && parser.name == "intent" && parser.depth == depth + 1) {
                intents.add(parseIntentElement(parser, packageName, depth + 1))
            }
            event = parser.next()
        }
        if (intents.isEmpty()) return null
        val launch = intents.last()
        val label = shortLabel.ifEmpty { longLabel }.ifEmpty { id }
        return ShortcutParseResult(id = id, label = label, launchIntent = launch)
    }

    private fun readLabel(parser: XmlResourceParser, res: android.content.res.Resources, attr: String): String {
        val rid = parser.getAttributeResourceValue(NS_ANDROID, attr, 0)
        if (rid != 0) {
            return runCatching { res.getString(rid) }.getOrElse { "" }.trim()
        }
        return parser.getAttributeValue(NS_ANDROID, attr)?.trim().orEmpty()
    }

    private fun parseIntentElement(
        parser: XmlResourceParser,
        defaultPackage: String,
        intentDepth: Int,
    ): Intent {
        val intent = Intent()
        applyIntentAttributesFromStartTag(intent, parser, defaultPackage)
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && parser.name == "intent" && parser.depth == intentDepth) {
                break
            }
            if (event == XmlPullParser.START_TAG && parser.depth == intentDepth + 1) {
                when (parser.name) {
                    "category" -> {
                        parser.getAttributeValue(NS_ANDROID, "name")?.let { intent.addCategory(it) }
                    }
                    "extra" -> applyExtraFromTag(intent, parser)
                }
            }
            event = parser.next()
        }
        return intent
    }

    private fun applyIntentAttributesFromStartTag(
        intent: Intent,
        parser: XmlResourceParser,
        defaultPackage: String,
    ) {
        parser.getAttributeValue(NS_ANDROID, "action")?.takeIf { it.isNotEmpty() }?.let { intent.action = it }
        parser.getAttributeValue(NS_ANDROID, "data")?.takeIf { it.isNotEmpty() }?.let {
            runCatching { intent.data = Uri.parse(it) }
        }
        parser.getAttributeValue(NS_ANDROID, "mimeType")?.takeIf { it.isNotEmpty() }?.let {
            intent.type = it
        }
        val targetPkg = parser.getAttributeValue(NS_ANDROID, "targetPackage")?.trim().orEmpty()
        val targetCls = parser.getAttributeValue(NS_ANDROID, "targetClass")?.trim().orEmpty()
        val pkg = targetPkg.ifEmpty { defaultPackage }
        if (targetCls.isNotEmpty()) {
            intent.component = ComponentName(pkg, targetCls)
        } else {
            intent.setPackage(pkg)
        }
        val flags = parser.getAttributeIntValue(NS_ANDROID, "flags", 0)
        if (flags != 0) intent.flags = flags
    }

    private fun applyExtraFromTag(intent: Intent, parser: XmlResourceParser) {
        val name = parser.getAttributeValue(NS_ANDROID, "name")?.trim().orEmpty()
        if (name.isEmpty()) return
        val valueStr = parser.getAttributeValue(NS_ANDROID, "value")
        if (valueStr != null) {
            intent.putExtra(name, valueStr)
            return
        }
        val intVal = parser.getAttributeIntValue(NS_ANDROID, "value", Int.MIN_VALUE)
        if (intVal != Int.MIN_VALUE) {
            intent.putExtra(name, intVal)
        }
    }

    private fun consumeUntilEnd(parser: XmlResourceParser, endName: String) {
        val startDepth = parser.depth
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && parser.name == endName && parser.depth == startDepth) {
                return
            }
            event = parser.next()
        }
    }

    private fun intentToPersistableUri(intent: Intent): String? {
        val flags = Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME
        return try {
            intent.toUri(flags)
        } catch (_: Exception) {
            try {
                intent.toUri(Intent.URI_INTENT_SCHEME)
            } catch (_: Exception) {
                null
            }
        }
    }
}
