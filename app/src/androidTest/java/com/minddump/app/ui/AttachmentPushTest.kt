package com.minddump.app.ui

import android.content.Context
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
 * Attachment push CRUD end-to-end tests against the real FNS server.
 *
 * Each test creates a capsule with one or more image attachments, triggers
 * FNS sync, and polls for the error toast (which auto-hides after 4s)
 * using a 1s polling cycle for up to 25s.
 *
 * Images are generated in-memory as PNG bitmaps, written to the app cache
 * directory, and passed to __mdBridge.addMedia() as file:// URIs.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class AttachmentPushTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    companion object {
        private const val FNS_SERVER_URL = "http://116.196.116.72:9000"
        private const val FNS_TOKEN = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEsIm5pY2tuYW1lIjoiIiwidG9rZW5JZCI6MTEsIm5vbmNlIjoiNFJPSHJveHdVd25iZUx3VCIsImlzcyI6ImZhc3Qtbm90ZS1zeW5jLXNlcnZpY2UiLCJzdWIiOiJ1c2VyLXRva2VuIiwiZXhwIjoxODEwODg1NjAyLCJuYmYiOjE3NzkzNDk2MDIsImlhdCI6MTc3OTM0OTYwMiwianRpIjoiMSJ9.Vth3ImXSvOgm5mEHybxy3y6Le2OtSl1mWmRl2o8jnOc"
        private const val FNS_VAULT = "minddmp-test"
        /** Max time to wait for sync to complete or fail (health check 6s + WS 8s + buffer) */
        private const val SYNC_TIMEOUT_MS = 25_000L
        /** Check for error toast every N ms (must be < 4000ms toast auto-hide) */
        private const val POLL_INTERVAL_MS = 1_000L
    }

    @Test
    fun attach_createCapsuleWithImage() {
        waitForWebView()
        configureFnsSync()

        val capsuleId = createCapsuleAndGetId("attach_create_image_" + System.currentTimeMillis())
        val fileUri = generatePngFileUri(100, 100)

        evaluateJavaScript("__mdBridge.addMedia('$capsuleId', '$fileUri', 'image/png')")
        Thread.sleep(500)

        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()
    }

    @Test
    fun attach_deleteAttachment() {
        waitForWebView()
        configureFnsSync()

        val capsuleId = createCapsuleAndGetId("attach_delete_" + System.currentTimeMillis())
        val mediaId = addMediaAndGetId(capsuleId)

        // First sync to push the attachment
        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()

        // Now delete the attachment
        evaluateJavaScript("__mdBridge.removeMedia($mediaId)")
        Thread.sleep(500)

        // Sync the delete
        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()
    }

    @Test
    fun attach_multipleImages() {
        waitForWebView()
        configureFnsSync()

        val capsuleId = createCapsuleAndGetId("attach_multi_" + System.currentTimeMillis())

        val uri1 = generatePngFileUri(100, 100, 0xFFFF0000.toInt())
        val uri2 = generatePngFileUri(100, 100, 0xFF00FF00.toInt())
        val uri3 = generatePngFileUri(100, 100, 0xFF0000FF.toInt())

        evaluateJavaScript("__mdBridge.addMedia('$capsuleId', '$uri1', 'image/png')")
        Thread.sleep(200)
        evaluateJavaScript("__mdBridge.addMedia('$capsuleId', '$uri2', 'image/png')")
        Thread.sleep(200)
        evaluateJavaScript("__mdBridge.addMedia('$capsuleId', '$uri3', 'image/png')")
        Thread.sleep(200)

        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()
    }

    // ── Helpers ──

    private fun waitForWebView() {
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    private fun configureFnsSync() {
        val settingsJson = """{
            "enableFnsSync":true,
            "fnsServerUrl":"$FNS_SERVER_URL",
            "fnsToken":"$FNS_TOKEN",
            "fnsVault":"$FNS_VAULT",
            "syncMode":"REALTIME_WS",
            "fnsAutoSyncOnHomeOpen":false,
            "fnsPeriodicSyncIntervalSeconds":0,
            "fnsClientDeviceName":"android-test-attach"
        }"""
        evaluateJavaScript("__mdBridge.updateSettings('${jsEscape(settingsJson)}')")
        Thread.sleep(500)
    }

    /**
     * Creates a capsule via the bridge and returns its UUID.
     *
     * Uses a CountDownLatch to capture the return value from the
     * evaluateJavascript callback. The callback runs on the WebView
     * render thread and signals the latch; the calling thread waits
     * up to 5 seconds for the result.
     */
    private fun createCapsuleAndGetId(content: String): String {
        val latch = CountDownLatch(1)
        var capsuleId = ""
        val script = "JSON.parse(__mdBridge.saveCapsule('{\"content\":\"$content\",\"capsuleType\":\"BLUE\",\"source\":\"test\"}'))"
        onView(allOf(isAssignableFrom(WebView::class.java), isDisplayed()))
            .perform(object : ViewAction {
                override fun getConstraints() = isAssignableFrom(WebView::class.java)
                override fun getDescription() = "createCapsule"
                override fun perform(uiController: UiController?, view: View) {
                    (view as WebView).evaluateJavascript(script) { value ->
                        val obj = JSONObject(value ?: "{}")
                        capsuleId = obj.optString("id", "")
                        latch.countDown()
                    }
                }
            })
        latch.await(5, TimeUnit.SECONDS)
        return capsuleId
    }

    /**
     * Adds a generated PNG image to the given capsule and returns the media item ID.
     *
     * Uses a CountDownLatch to capture the return value from the
     * evaluateJavascript callback. Throws if the media ID is 0 (invalid).
     */
    private fun addMediaAndGetId(capsuleId: String): Long {
        val latch = CountDownLatch(1)
        var mediaId = 0L
        val fileUri = generatePngFileUri(100, 100)
        val script = "JSON.parse(__mdBridge.addMedia('$capsuleId', '$fileUri', 'image/png'))"
        onView(allOf(isAssignableFrom(WebView::class.java), isDisplayed()))
            .perform(object : ViewAction {
                override fun getConstraints() = isAssignableFrom(WebView::class.java)
                override fun getDescription() = "addMedia"
                override fun perform(uiController: UiController?, view: View) {
                    (view as WebView).evaluateJavascript(script) { value ->
                        val obj = JSONObject(value ?: "{}")
                        mediaId = obj.optLong("id", 0L)
                        latch.countDown()
                    }
                }
            })
        latch.await(5, TimeUnit.SECONDS)
        if (mediaId == 0L) throw RuntimeException("addMedia returned invalid id")
        return mediaId
    }

    /** Generate a PNG file in the app cache directory and return its file:// URI. */
    private fun generatePngFileUri(width: Int, height: Int, color: Int = 0xFF4488FF.toInt()): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = generatePng(width, height, color)
        return bytes.toFileUri(context, "test_${width}x${height}_${color}.png")
    }

    /** Create an in-memory PNG bitmap and return it as raw bytes. */
    private fun generatePng(width: Int, height: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /** Write raw bytes to a file in the given context's cache dir and return the URI. */
    private fun ByteArray.toFileUri(context: Context, name: String): String {
        val file = File(context.cacheDir, name)
        file.writeBytes(this)
        return file.toURI().toString()
    }

    /**
     * Poll for the error toast every [POLL_INTERVAL_MS] for up to [SYNC_TIMEOUT_MS].
     * The toast auto-hides after 4s, so polling every 1s ensures we catch it.
     *
     * If the toast is found -> sync failed. If no toast after timeout -> sync succeeded.
     */
    private fun waitForSyncWithPolling() {
        val deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            // Check for error toast
            if (isErrorToastVisible()) {
                fail("sync_error_toast_found — sync failed")
            }
            Thread.sleep(POLL_INTERVAL_MS)
        }
    }

    /**
     * Returns true if the sync-error-toast element is currently present in the DOM.
     */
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
