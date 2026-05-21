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
import com.minddump.app.testserver.FnsScenario
import com.minddump.app.testserver.MockFnsServer
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.allOf
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

/**
 * UI tests for home page pull-to-refresh triggering FNS sync.
 *
 * Uses @HiltAndroidTest so TestSyncModule replaces the production
 * FnsSyncModule with MockFnsServer. We inject settings via JS bridge
 * to point the sync engine at the mock server, then simulate a
 * pull-to-refresh gesture using UiAutomator.
 */
@HiltAndroidTest
@LargeTest
@RunWith(AndroidJUnit4::class)
class PullToRefreshTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Inject
    lateinit var mockServer: MockFnsServer

    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        hiltRule.inject()
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        mockServer.resetReceivedPushes()
    }

    // ──────────────────────────────────────────────
    // Tests
    // ──────────────────────────────────────────────

    @Test
    fun pullToRefresh_emptyServer_noError() {
        // 1. Wait for WebView to render home page
        waitForHomeHeader()

        // 2. Inject FNS settings pointing to mock server
        injectMockFnsSettings()

        // 3. Set server scenario — no data
        mockServer.setScenario(FnsScenario.EMPTY)

        // 4. Simulate pull-to-refresh gesture
        simulatePullToRefresh()

        // 5. Wait long enough for sync to complete
        waitMillis(8000)

        // 6. Verify no error toast appeared
        assertNoSyncErrorToast()
    }

    @Test
    fun pullToRefresh_pullsThreeCapsules_intoHomeList() {
        // 1. Wait for WebView
        waitForHomeHeader()

        // 2. Inject FNS settings
        injectMockFnsSettings()

        // 3. Set server scenario — 3 capsules to pull
        mockServer.setScenario(FnsScenario.PULL_THREE_CAPSULES)

        // 4. Pull to refresh
        simulatePullToRefresh()

        // 5. Wait for synced capsules to appear in the list
        waitForCondition({
            try {
                onWebView()
                    .withElement(findElement(
                        Locator.CSS_SELECTOR,
                        "[data-testid=\"capsule-list\"]"
                    ))
                    .check(webMatches(
                        DriverAtoms.getText(),
                        containsString("测试胶囊 1")
                    ))
                true
            } catch (_: Exception) {
                false
            }
        }, timeoutMs = 20000)

        // 6. Verify no error toast
        assertNoSyncErrorToast()
    }

    @Test
    fun pullToRefresh_serverError_showsErrorToast() {
        // 1. Wait for WebView
        waitForHomeHeader()

        // 2. Inject FNS settings
        injectMockFnsSettings()

        // 3. Set server scenario — server returns error
        mockServer.setScenario(FnsScenario.SERVER_ERROR)

        // 4. Pull to refresh
        simulatePullToRefresh()

        // 5. Wait for sync error toast to appear
        waitForCondition({
            try {
                onWebView()
                    .withElement(findElement(
                        Locator.CSS_SELECTOR,
                        "[data-testid=\"sync-error-toast\"]"
                    ))
                    .check(webMatches(
                        DriverAtoms.getText(),
                        containsString("同步失败")
                    ))
                true
            } catch (_: Exception) {
                false
            }
        }, timeoutMs = 15000)

        // If we reach here without timeout, the error toast was found — pass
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
     * Injects FNS sync settings via __mdBridge.updateSettings()
     * so the sync engine connects to MockFnsServer instead of the real server.
     */
    private fun injectMockFnsSettings() {
        val settingsJson = buildString {
            append("{")
            append("\"enableFnsSync\":true,")
            append("\"fnsServerUrl\":\"${mockServer.localUrl}\",")
            append("\"fnsToken\":\"test-token\",")
            append("\"fnsVault\":\"test-vault\",")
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
        val startY = location[1] + 30            // Just below top edge
        val endY = startY + 200                   // Drag down 200px (well past 60px threshold)

        waitMillis(300)

        // Slow swipe (50 steps ≈ 500-800ms) so the WebView registers the gesture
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

    private fun waitForCondition(
        condition: () -> Boolean,
        timeoutMs: Long = 15000,
        pollMs: Long = 500
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(pollMs)
        }
        throw AssertionError("Condition not met within ${timeoutMs}ms")
    }

    private fun assertNoSyncErrorToast(timeoutMs: Long = 12000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                onWebView()
                    .withElement(findElement(
                        Locator.CSS_SELECTOR,
                        "[data-testid=\"sync-error-toast\"]"
                    ))
                    .check(webMatches(DriverAtoms.getText(), containsString("unused")))
                throw AssertionError("sync_error_toast_found")
            } catch (e: AssertionError) {
                throw e
            } catch (_: Exception) {
                Thread.sleep(300)
            }
        }
    }

    private fun waitMillis(ms: Long) {
        Thread.sleep(ms)
    }
}
