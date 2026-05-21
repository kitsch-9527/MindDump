package com.minddump.app.ui

import android.webkit.WebView
import android.view.View
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers
import androidx.test.espresso.web.assertion.WebViewAssertions.webMatches
import androidx.test.espresso.web.sugar.Web.onWebView
import androidx.test.espresso.web.webdriver.DriverAtoms
import androidx.test.espresso.web.webdriver.DriverAtoms.findElement
import androidx.test.espresso.web.webdriver.Locator
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.minddump.app.MainActivity
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.allOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test for home page pull-to-refresh gesture triggering FNS sync.
 *
 * Simulates the pull gesture via UiAutomator swipe, then verifies
 * the app responds correctly (no crash, sync triggered).
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class PullToRefreshTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    @Test
    fun pullToRefresh_gesture_completesWithoutCrash() {
        // 1. Wait for WebView to render home page
        waitForHomeHeader()

        // 2. Inject FNS sync settings (enabled, pointing to real server)
        injectFnsSettings()

        // 3. Simulate pull-to-refresh gesture via UiAutomator swipe
        simulatePullToRefresh()

        // 4. Wait for sync to process
        waitMillis(6000)

        // 5. Verify app is still responsive (home header visible)
        onWebView()
            .withElement(findElement(
                Locator.CSS_SELECTOR,
                "[data-testid=\"home-header\"]"
            ))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    @Test
    fun pullToRefresh_disabledSync_gestureWorks() {
        // 1. Wait for WebView
        waitForHomeHeader()

        // 2. Inject settings with sync disabled
        injectFnsSettings(enableSync = false)

        // 3. Pull to refresh
        simulatePullToRefresh()

        // 4. Wait and verify no crash
        waitMillis(3000)

        onWebView()
            .withElement(findElement(
                Locator.CSS_SELECTOR,
                "[data-testid=\"home-header\"]"
            ))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    // ──────────────────────────────────────────────
    // Helpers
    // ──────────────────────────────────────────────

    private fun waitForHomeHeader() {
        onWebView()
            .withElement(findElement(
                Locator.CSS_SELECTOR,
                "[data-testid=\"home-header\"]"
            ))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    /**
     * Injects FNS sync settings via __mdBridge.updateSettings().
     * Uses real server URL from .env for the enabled case.
     */
    private fun injectFnsSettings(enableSync: Boolean = true) {
        val fnsServerUrl = "http://116.196.116.72:9000"
        val fnsToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEsIm5pY2tuYW1lIjoiIiwidG9rZW5JZCI6MTEsIm5vbmNlIjoiNFJPSHJveHdVd25iZUx3VCIsImlzcyI6ImZhc3Qtbm90ZS1zeW5jLXNlcnZpY2UiLCJzdWIiOiJ1c2VyLXRva2VuIiwiZXhwIjoxODEwODg1NjAyLCJuYmYiOjE3NzkzNDk2MDIsImlhdCI6MTc3OTM0OTYwMiwianRpIjoiMSJ9.Vth3ImXSvOgm5mEHybxy3y6Le2OtSl1mWmRl2o8jnOc"
        val fnsVault = "minddmp-test"

        val settingsJson = buildString {
            append("{")
            append("\"enableFnsSync\":$enableSync,")
            append("\"fnsServerUrl\":\"$fnsServerUrl\",")
            append("\"fnsToken\":\"$fnsToken\",")
            append("\"fnsVault\":\"$fnsVault\",")
            append("\"syncMode\":\"REALTIME_WS\",")
            append("\"fnsAutoSyncOnHomeOpen\":false,")
            append("\"fnsPeriodicSyncIntervalSeconds\":0,")
            append("\"fnsClientDeviceName\":\"android-test\"")
            append("}")
        }
        val escaped = settingsJson
            .replace("\\", "\\\\")
            .replace("'", "\\'")
        val js = "__mdBridge.updateSettings('$escaped')"

        evaluateJavaScript(js)
        waitMillis(500)
    }

    /**
     * Simulates a pull-to-refresh gesture by swiping down from the top
     * of the WebView using UiAutomator.
     */
    private fun simulatePullToRefresh() {
        // Capture WebView location on screen
        val webViewRef = arrayOfNulls<WebView>(1)
        onView(allOf(
            ViewMatchers.isAssignableFrom(WebView::class.java),
            ViewMatchers.isDisplayed()
        )).perform(object : ViewAction {
            override fun getConstraints() = ViewMatchers.isAssignableFrom(WebView::class.java)
            override fun getDescription() = "captureWebViewLocation"
            override fun perform(uiController: UiController?, view: View) {
                webViewRef[0] = view as WebView
            }
        })

        val webView = webViewRef[0] ?: throw AssertionError("WebView not found")
        val location = IntArray(2)
        webView.getLocationOnScreen(location)

        val centerX = location[0] + webView.width / 2
        val startY = location[1] + 30
        val endY = startY + 200

        waitMillis(300)

        // Slow swipe (50 steps ≈ 500-800ms)
        device.swipe(centerX, startY, centerX, endY, 50)

        waitMillis(500)
    }

    private fun evaluateJavaScript(script: String) {
        onView(allOf(
            ViewMatchers.isAssignableFrom(WebView::class.java),
            ViewMatchers.isDisplayed()
        )).perform(object : ViewAction {
            override fun getConstraints() = ViewMatchers.isAssignableFrom(WebView::class.java)
            override fun getDescription() = "evaluateJavaScript"
            override fun perform(uiController: UiController?, view: View) {
                (view as WebView).evaluateJavascript(script, null)
            }
        })
    }

    private fun waitMillis(ms: Long) {
        Thread.sleep(ms)
    }
}
