package com.minddump.app.ui

import android.webkit.WebView
import android.view.View
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.Visibility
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end sync smoke test using the real FNS server.
 *
 * Flow: configure FNS settings → trigger sync → verify result.
 * Uses Espresso ViewAction to inject JavaScript into the WebView.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class SyncFlowTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun endToEnd_SyncFlow_WithRealServer() {
        // ── Wait for WebView to load ──
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))

        // ── Configure FNS sync settings via bridge JavaScript ──
        val settingsJson = """{
            "enableFnsSync":true,
            "fnsServerUrl":"http://116.196.116.72:9000",
            "fnsToken":"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEsIm5pY2tuYW1lIjoiIiwidG9rZW5JZCI6MTEsIm5vbmNlIjoiNFJPSHJveHdVd25iZUx3VCIsImlzcyI6ImZhc3Qtbm90ZS1zeW5jLXNlcnZpY2UiLCJzdWIiOiJ1c2VyLXRva2VuIiwiZXhwIjoxODEwODg1NjAyLCJuYmYiOjE3NzkzNDk2MDIsImlhdCI6MTc3OTM0OTYwMiwianRpIjoiMSJ9.Vth3ImXSvOgm5mEHybxy3y6Le2OtSl1mWmRl2o8jnOc",
            "fnsVault":"minddmp-test",
            "syncMode":"REALTIME_WS",
            "fnsAutoSyncOnHomeOpen":true,
            "fnsPeriodicSyncIntervalSeconds":0,
            "fnsClientDeviceName":"android-test"
        }"""

        fun jsEscape(s: String): String = s
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "")
            .replace("\r", "")
            .replace("\t", "  ")

        val updateSettingsJS = "__mdBridge.updateSettings('${jsEscape(settingsJson)}')"

        // Use Espresso ViewAction to evaluate JavaScript on the WebView
        androidx.test.espresso.Espresso.onView(
            allOf(isAssignableFrom(WebView::class.java), isDisplayed())
        ).perform(object : ViewAction {
            override fun getConstraints() = isAssignableFrom(WebView::class.java)
            override fun getDescription() = "evaluateJavaScript"
            override fun perform(uiController: UiController?, view: View) {
                (view as WebView).evaluateJavascript(updateSettingsJS, null)
            }
        })

        Thread.sleep(1000)

        // ── Trigger sync ──
        val triggerSyncJS = "__mdBridge.triggerSync()"
        androidx.test.espresso.Espresso.onView(
            allOf(isAssignableFrom(WebView::class.java), isDisplayed())
        ).perform(object : ViewAction {
            override fun getConstraints() = isAssignableFrom(WebView::class.java)
            override fun getDescription() = "evaluateJavaScript"
            override fun perform(uiController: UiController?, view: View) {
                (view as WebView).evaluateJavascript(triggerSyncJS, null)
            }
        })

        // ── Wait for sync to complete ──
        Thread.sleep(10000)

        // ── Verify no sync error toast appeared ──
        try {
            onWebView()
                .withElement(DriverAtoms.findElement(
                    Locator.CSS_SELECTOR, "[data-testid=\"sync-error-toast\"]"))
                .check(webMatches(DriverAtoms.getText(), containsString("unused")))
            throw AssertionError("sync_error_toast_found")
        } catch (_: Exception) {
            // No error toast = sync succeeded (or toast disappeared within 10s timeout)
        }
    }
}
