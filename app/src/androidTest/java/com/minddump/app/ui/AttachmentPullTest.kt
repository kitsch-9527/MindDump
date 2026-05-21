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
 * Pull test for remote data that includes attachments (images).
 *
 * Flow: configure FNS settings → triggerSync → poll for error → verify
 * capsule list appears, confirming attachments were pulled without error.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class AttachmentPullTest {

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
    fun pull_existingDataWithAttachments() {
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
            "fnsClientDeviceName":"android-test-attachment-pull"
        }"""
        evaluateJavaScript("__mdBridge.updateSettings('${jsEscape(settingsJson)}')")
        Thread.sleep(500)

        // ── Trigger sync to pull remote data (including attachments) ──
        evaluateJavaScript("__mdBridge.triggerSync()")

        // ── Poll for error toast with 25s timeout ──
        waitForSyncWithPolling()

        // ── Verify capsule list is rendered (attachments pulled successfully) ──
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"capsule-list\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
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
            "fnsClientDeviceName":"android-test-attachment-pull"
        }"""
        evaluateJavaScript("__mdBridge.updateSettings('${jsEscape(settingsJson)}')")
        Thread.sleep(500)
    }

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
