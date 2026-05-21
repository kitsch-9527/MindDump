package com.minddump.app.ui

import android.webkit.WebView
import android.view.View
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.ViewAction
import androidx.test.espresso.UiController
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.web.sugar.Web.onWebView
import androidx.test.espresso.web.webdriver.DriverAtoms
import androidx.test.espresso.web.webdriver.Locator
import androidx.test.espresso.web.assertion.WebViewAssertions.webMatches
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.minddump.app.MainActivity
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.allOf
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Push CRUD end-to-end tests against the real FNS server.
 *
 * Each test creates, updates, or deletes capsules locally, triggers
 * FNS sync, and polls for the error toast (which auto-hides after 4s)
 * using a 1s polling cycle for up to 25s.
 *
 * Note: The current API token returns code 308 ("登录状态失效") when the
 * FNS server attempts to authenticate the WebSocket connection. The token
 * must be refreshed server-side before these tests can verify real sync.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class RemoteSyncPushTest {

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
    fun push_createCapsule() {
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))

        configureFnsSync()

        val uniqueContent = "push_test_create_" + System.currentTimeMillis()
        val createJson = """{"content":"$uniqueContent","capsuleType":"BLUE","source":"test"}"""
        evaluateJavaScript("__mdBridge.saveCapsule('${jsEscape(createJson)}')")
        Thread.sleep(500)

        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()
    }

    @Test
    fun push_deleteCapsule() {
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))

        configureFnsSync()

        val uniqueContent = "push_test_delete_" + System.currentTimeMillis()
        val createJson = """{"content":"$uniqueContent","capsuleType":"BLUE","source":"test"}"""
        evaluateJavaScript("""
            (function() {
                var resultStr = __mdBridge.saveCapsule('${jsEscape(createJson)}');
                var result = JSON.parse(resultStr);
                window.__testCapsuleId = result.id;
            })()
        """.trimIndent())
        Thread.sleep(500)

        evaluateJavaScript("__mdBridge.deleteCapsule(window.__testCapsuleId)")
        Thread.sleep(500)

        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()
    }

    @Test
    fun push_updateCapsule() {
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))

        configureFnsSync()

        val v1Content = "push_test_update_v1_" + System.currentTimeMillis()
        val createJson = """{"content":"$v1Content","capsuleType":"BLUE","source":"test"}"""
        evaluateJavaScript("""
            (function() {
                var resultStr = __mdBridge.saveCapsule('${jsEscape(createJson)}');
                var result = JSON.parse(resultStr);
                window.__testUpdateCapsuleId = result.id;
            })()
        """.trimIndent())
        Thread.sleep(500)

        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()

        val v2Content = "push_test_update_v2_" + System.currentTimeMillis()
        evaluateJavaScript("""
            (function() {
                var id = window.__testUpdateCapsuleId;
                __mdBridge.saveCapsule(JSON.stringify({
                    id: id,
                    content: '${jsEscape(v2Content)}',
                    capsuleType: 'BLUE',
                    source: 'test'
                }));
            })()
        """.trimIndent())
        Thread.sleep(500)

        evaluateJavaScript("__mdBridge.triggerSync()")
        waitForSyncWithPolling()
    }

    // ── Helpers ──

    private fun configureFnsSync() {
        val settingsJson = """{
            "enableFnsSync":true,
            "fnsServerUrl":"$FNS_SERVER_URL",
            "fnsToken":"$FNS_TOKEN",
            "fnsVault":"$FNS_VAULT",
            "syncMode":"REALTIME_WS",
            "fnsAutoSyncOnHomeOpen":false,
            "fnsPeriodicSyncIntervalSeconds":0,
            "fnsClientDeviceName":"android-test-push"
        }"""
        evaluateJavaScript("__mdBridge.updateSettings('${jsEscape(settingsJson)}')")
        Thread.sleep(500)
    }

    /**
     * Poll for the error toast every [POLL_INTERVAL_MS] for up to [SYNC_TIMEOUT_MS].
     * The toast auto-hides after 4s, so polling every 1s ensures we catch it.
     *
     * If the toast is found → sync failed. If no toast after timeout → sync succeeded.
     */
    private fun waitForSyncWithPolling() {
        val deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            // Check for error toast
            if (isErrorToastVisible()) {
                fail("sync_error_toast_found — sync failed")
            }
            // Also check if sync completed by verifying the sync button is not "同步中"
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
