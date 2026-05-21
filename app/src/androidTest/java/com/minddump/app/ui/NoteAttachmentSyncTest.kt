package com.minddump.app.ui

import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.view.View
import android.webkit.WebView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.web.assertion.WebViewAssertions.webMatches
import androidx.test.espresso.web.sugar.Web.onWebView
import androidx.test.espresso.web.webdriver.DriverAtoms
import androidx.test.espresso.web.webdriver.Locator
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.minddump.app.MainActivity
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.containsString
import org.json.JSONObject
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * End-to-end test for syncing a note with an attachment (image).
 *
 * Flow: create capsule → add image attachment → push sync → pull sync →
 * verify no error toast or crash.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class NoteAttachmentSyncTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    companion object {
        private const val FNS_SERVER_URL = "http://116.196.116.72:9000"
        private const val FNS_TOKEN = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEsIm5pY2tuYW1lIjoiIiwidG9rZW5JZCI6MTEsIm5vbmNlIjoiNFJPSHJveHdVd25iZUx3VCIsImlzcyI6ImZhc3Qtbm90ZS1zeW5jLXNlcnZpY2UiLCJzdWIiOiJ1c2VyLXRva2VuIiwiZXhwIjoxODEwODg1NjAyLCJuYmYiOjE3NzkzNDk2MDIsImlhdCI6MTc3OTM0OTYwMiwianRpIjoiMSJ9.Vth3ImXSvOgm5mEHybxy3y6Le2OtSl1mWmRl2o8jnOc"
        private const val FNS_VAULT = "minddmp-test"
        private const val SYNC_TIMEOUT_MS = 25_000L
        private const val POLL_INTERVAL_MS = 1_000L
    }

    @Test
    fun noteWithAttachment_pushAndPull() {
        // ── Wait for WebView to finish loading ──
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))

        // ── Configure FNS sync settings ──
        val settingsJson = """{
            "enableFnsSync":true,
            "fnsServerUrl":"$FNS_SERVER_URL",
            "fnsToken":"$FNS_TOKEN",
            "fnsVault":"$FNS_VAULT",
            "syncMode":"REALTIME_WS",
            "fnsAutoSyncOnHomeOpen":false,
            "fnsPeriodicSyncIntervalSeconds":0,
            "fnsClientDeviceName":"android-test-note-attachment"
        }"""
        evaluateJavaScript("__mdBridge.updateSettings('${jsEscape(settingsJson)}')")
        Thread.sleep(500)

        // ── Generate a test PNG image ──
        val imageBytes = generatePng()

        // ── Write the image to app cache ──
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val imgFile = File(ctx.cacheDir, "test_${System.currentTimeMillis()}.png")
        imgFile.writeBytes(imageBytes)
        val fileUri = imgFile.toURI().toString()

        // ── Create a capsule via bridge and capture its ID ──
        val uniqueContent = "note_attachment_test_" + System.currentTimeMillis()
        val createJson = """{"content":"$uniqueContent","capsuleType":"BLUE","source":"test"}"""

        val latch = CountDownLatch(1)
        var capsuleId = ""

        onView(allOf(isAssignableFrom(WebView::class.java), isDisplayed()))
            .perform(object : ViewAction {
                override fun getConstraints() = isAssignableFrom(WebView::class.java)
                override fun getDescription() = "createCapsule"
                override fun perform(uiController: UiController?, view: View) {
                    (view as WebView).evaluateJavascript(
                        "JSON.parse(__mdBridge.saveCapsule('${jsEscape(createJson)}'))"
                    ) { value ->
                        capsuleId = JSONObject(value ?: "{}").optString("id", "")
                        latch.countDown()
                    }
                }
            })

        latch.await(5, TimeUnit.SECONDS)
        if (capsuleId.isEmpty()) {
            fail("Failed to create capsule — no ID returned")
        }

        // ── Add the image as a media item to the capsule ──
        evaluateJavaScript("__mdBridge.addMedia('$capsuleId', '$fileUri', 'image/png')")
        Thread.sleep(500)

        // ── Trigger initial sync (push capsule + attachment) ──
        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()

        // ── Trigger second sync (pull to verify no crash) ──
        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()

        // ── Verify no crash by checking the home header is still present ──
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    // ── Image generation ──

    private fun generatePng(): ByteArray {
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF4488FF.toInt())
        val out = ByteArrayOutputStream()
        bmp.compress(CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    // ── Sync helpers ──

    private fun waitForSyncWithPolling() {
        val deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (isErrorToastVisible()) {
                fail("sync_error_toast_found — sync failed")
            }
            Thread.sleep(POLL_INTERVAL_MS)
        }
    }

    private fun isErrorToastVisible(): Boolean {
        return try {
            onWebView()
                .withElement(DriverAtoms.findElement(
                    Locator.CSS_SELECTOR, "[data-testid=\"sync-error-toast\"]"))
                .check(webMatches(DriverAtoms.getText(), containsString("同步失败")))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun evaluateJavaScript(script: String) {
        onView(allOf(isAssignableFrom(WebView::class.java), isDisplayed()))
            .perform(object : ViewAction {
                override fun getConstraints() = isAssignableFrom(WebView::class.java)
                override fun getDescription() = "evaluateJavaScript"
                override fun perform(uiController: UiController?, view: View) {
                    (view as WebView).evaluateJavascript(script, null)
                }
            })
    }

    private fun jsEscape(s: String): String = s
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\n", "")
        .replace("\r", "")
        .replace("\t", "  ")
}
