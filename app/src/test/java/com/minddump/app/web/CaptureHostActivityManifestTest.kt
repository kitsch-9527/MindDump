package com.minddump.app.web

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * 音量键悬浮录入宿主契约（06 号 R1 落地页统一）。
 *
 * 回归背景（2026-11 迁移）：
 * - 原生浮层 FlashNoteOverlayActivity 退役后，`ACTION_CAPTURE` 必须由半透明宿主承接，
 *   否则音量键退化为「全屏打开主界面」，丢失悬浮效果；
 * - `taskAffinity=""` 独立任务：NEW_TASK 下不并入应用任务，半透明窗背后露出的才是
 *   用户当前应用（同为旧浮层的回归教训，见 service 侧已删除的 FlashNoteOverlayManifestTest）；
 * - `windowSoftInputMode=adjustResize`：卡片内 vditor 编辑器打字时窗口压缩，不被 IME 遮挡。
 */
class CaptureHostActivityManifestTest {

    @Test
    fun `capture host owns its task and floats over other apps`() {
        val activity = captureHostActivity()

        assertEquals(
            "CaptureHostActivity must declare android:taskAffinity=\"\" " +
                "(otherwise NEW_TASK merges it into the MainActivity task and the " +
                "translucent window shows MindDump instead of the user's current app)",
            "",
            activity.getAttributeNS(ANDROID_NS, "taskAffinity"),
        )
        assertEquals("singleTop", activity.getAttributeNS(ANDROID_NS, "launchMode"))
        assertEquals("true", activity.getAttributeNS(ANDROID_NS, "excludeFromRecents"))
        assertEquals("true", activity.getAttributeNS(ANDROID_NS, "showWhenLocked"))
        assertEquals("true", activity.getAttributeNS(ANDROID_NS, "turnScreenOn"))
        assertEquals(
            "capture editor needs adjustResize so the IME does not cover the input area",
            "adjustResize",
            activity.getAttributeNS(ANDROID_NS, "windowSoftInputMode"),
        )
        assertTrue(
            "CaptureHostActivity must use the translucent Theme.MindDump.Overlay, got " +
                activity.getAttributeNS(ANDROID_NS, "theme"),
            activity.getAttributeNS(ANDROID_NS, "theme").endsWith("Theme.MindDump.Overlay"),
        )
    }

    @Test
    fun `ACTION_CAPTURE resolves to capture host only`() {
        val document = appManifest()

        val host = captureHostActivity()
        assertTrue(
            "CaptureHostActivity must declare the ACTION_CAPTURE intent-filter",
            hasCaptureAction(host),
        )

        val activities = document.getElementsByTagName("activity")
        var declarations = 0
        for (i in 0 until activities.length) {
            val activity = activities.item(i) as Element
            if (hasCaptureAction(activity)) declarations += 1
        }
        assertEquals(
            "ACTION_CAPTURE must be declared exactly once (on CaptureHostActivity); " +
                "a second declaration (e.g. on MainActivity) splits the trigger target",
            1,
            declarations,
        )
    }

    @Test
    fun `overlay theme is full-bleed translucent without floating window`() {
        val themesFile = resolveExisting(
            listOf(
                "src/main/res/values/themes.xml",
                "app/src/main/res/values/themes.xml",
            ),
        )
        val themes = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(themesFile)
        val styles = themes.getElementsByTagName("style")
        var overlay: Element? = null
        for (i in 0 until styles.length) {
            val style = styles.item(i) as Element
            if (style.getAttribute("name") == "Theme.MindDump.Overlay") overlay = style
        }
        assertNotNull("Theme.MindDump.Overlay must exist in themes.xml", overlay)

        val style = overlay!!
        val items = mutableMapOf<String, String>()
        for (i in 0 until style.childNodes.length) {
            val node = style.childNodes.item(i)
            if (node is Element && node.tagName == "item") {
                items[node.getAttribute("name")] = node.textContent.trim()
            }
        }
        assertEquals("true", items["android:windowIsTranslucent"])
        assertEquals("@android:color/transparent", items["android:windowBackground"])
        assertEquals(
            "windowIsFloating must stay off: floating windows do not extend behind system " +
                "bars, so the tap-outside-to-close layer cannot cover the full screen",
            null,
            items["android:windowIsFloating"],
        )
    }

    // ── helpers ─────────────────────────────────────────────────────────────────

    private fun captureHostActivity(): Element {
        val document = appManifest()
        val activities = document.getElementsByTagName("activity")
        for (i in 0 until activities.length) {
            val activity = activities.item(i) as Element
            if (activity.getAttributeNS(ANDROID_NS, "name").endsWith(".web.CaptureHostActivity")) {
                return activity
            }
        }
        error("CaptureHostActivity not found in ${resolveManifest().absolutePath}")
    }

    private fun hasCaptureAction(activity: Element): Boolean {
        val filters = activity.getElementsByTagName("intent-filter")
        for (i in 0 until filters.length) {
            val filter = filters.item(i) as Element
            val actions = filter.getElementsByTagName("action")
            for (j in 0 until actions.length) {
                if ((actions.item(j) as Element).getAttributeNS(ANDROID_NS, "name") == ACTION_CAPTURE) {
                    return true
                }
            }
        }
        return false
    }

    private fun appManifest(): Document =
        DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(resolveManifest())

    private fun resolveManifest(): File = resolveExisting(
        listOf(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml",
        ),
    )

    private fun resolveExisting(candidates: List<String>): File =
        candidates.map(::File).firstOrNull { it.isFile }
            ?: error("none of $candidates found; cwd=${File(".").absolutePath}")

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        const val ACTION_CAPTURE = "com.minddump.app.action.CAPTURE"
    }
}
