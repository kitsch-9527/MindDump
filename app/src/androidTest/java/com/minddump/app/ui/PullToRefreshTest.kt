package com.minddump.app.ui

import android.graphics.Rect
import android.webkit.WebView
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.minddump.app.MainActivity
import org.junit.Assert
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test for home page pull-to-refresh gesture triggering FNS sync.
 *
 * Uses ONLY UiAutomator to avoid Espresso InputManager crash on SDK 37+.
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
        // 1. Wait for WebView to appear
        device.wait(Until.hasObject(By.clazz("android.webkit.WebView")), 15000)

        // 2. Wait for WebView to render home page (wait for content to settle)
        Thread.sleep(4000)

        // 3. Inject FNS settings
        injectFnsSettings()

        // 4. Simulate pull-to-refresh
        simulatePullToRefresh()

        // 5. Log WebView URL after gesture
        activityRule.scenario.onActivity { activity ->
            val wv = findWebView(activity.window.decorView)
            android.util.Log.i("PTRTest", "After gesture WV: $wv url=${wv?.url}")
        }

        // 6. Wait for sync to process
        Thread.sleep(6000)

        // 7. Verify app is still showing home content
        val headerOk = checkHomeHeaderViaJs()
        android.util.Log.i("PTRTest", "headerOk=$headerOk")
        Assert.assertTrue("Home header should be visible after pull-to-refresh", headerOk)
    }

    @Test
    fun pullToRefresh_disabledSync_gestureWorks() {
        device.wait(Until.hasObject(By.clazz("android.webkit.WebView")), 15000)
        Thread.sleep(4000)

        injectFnsSettings(enableSync = false)
        simulatePullToRefresh()
        Thread.sleep(4000)

        val headerOk = checkHomeHeaderViaJs()
        Assert.assertTrue("Home header should be visible after pull-to-refresh", headerOk)
    }

    // ──────────────────────────────────────────────
    // Helpers
    // ──────────────────────────────────────────────

    /**
     * Uses evaluateJavascript fire-and-forget to set __mdBridge.syncResult,
     * then polls with evaluateJavascript fire-and-forget to read it back.
     *
     * This avoids needing the callback result — we write to a global JS
     * variable and then use a simple DOM check via UI.
     */
    private fun checkHomeHeaderViaJs(): Boolean {
        val found = arrayOfNulls<String>(1)
        val latch = java.util.concurrent.CountDownLatch(1)

        activityRule.scenario.onActivity { activity ->
            val wv = findWebView(activity.window.decorView)
            if (wv == null) { latch.countDown(); return@onActivity }

            val js = "!!document.querySelector('[data-testid=\"home-header\"]')"
            wv.evaluateJavascript(js, object : android.webkit.ValueCallback<String> {
                override fun onReceiveValue(value: String?) {
                    android.util.Log.i("PTRTest", "checkHomeHeader: $value")
                    found[0] = value
                    latch.countDown()
                }
            })
        }

        latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        return found[0] == "true"
    }

    private fun injectFnsSettings(enableSync: Boolean = true) {
        val json = buildString {
            append("{")
            append("\"enableFnsSync\":$enableSync,")
            append("\"fnsServerUrl\":\"http://116.196.116.72:9000\",")
            append("\"fnsToken\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1aWQiOjEsIm5pY2tuYW1lIjoiIiwidG9rZW5JZCI6MTEsIm5vbmNlIjoiNFJPSHJveHdVd25iZUx3VCIsImlzcyI6ImZhc3Qtbm90ZS1zeW5jLXNlcnZpY2UiLCJzdWIiOiJ1c2VyLXRva2VuIiwiZXhwIjoxODEwODg1NjAyLCJuYmYiOjE3NzkzNDk2MDIsImlhdCI6MTc3OTM0OTYwMiwianRpIjoiMSJ9.Vth3ImXSvOgm5mEHybxy3y6Le2OtSl1mWmRl2o8jnOc\",")
            append("\"fnsVault\":\"minddmp-test\",")
            append("\"syncMode\":\"REALTIME_WS\",")
            append("\"fnsAutoSyncOnHomeOpen\":false,")
            append("\"fnsPeriodicSyncIntervalSeconds\":0,")
            append("\"fnsClientDeviceName\":\"android-test\"")
            append("}")
        }
        val escaped = json.replace("\\", "\\\\").replace("'", "\\'")

        activityRule.scenario.onActivity { activity ->
            findWebView(activity.window.decorView)?.evaluateJavascript(
                "__mdBridge.updateSettings('$escaped')", null
            )
        }
        Thread.sleep(500)
    }

    private fun simulatePullToRefresh() {
        // Get WebView screen coordinates via onActivity (not UiAutomator)
        val location = IntArray(2)
        val size = IntArray(2)

        activityRule.scenario.onActivity { activity ->
            val wv = findWebView(activity.window.decorView)
            if (wv != null) {
                wv.getLocationOnScreen(location)
                size[0] = wv.width
                size[1] = wv.height
                android.util.Log.i("PTRTest", "WebView dims: loc=(${location[0]},${location[1]}) size=(${wv.width},${wv.height})")
            } else {
                android.util.Log.i("PTRTest", "simulatePullToRefresh: WebView not found")
            }
        }

        Assume.assumeTrue("WebView has valid size", size[0] > 0 && size[1] > 0)

        val centerX = location[0] + size[0] / 2
        val startY = location[1] + 30
        val endY = startY + 200

        Thread.sleep(300)
        device.swipe(centerX, startY, centerX, endY, 50)
        Thread.sleep(500)
    }

    private fun findWebView(root: android.view.View): WebView? {
        val queue = java.util.LinkedList<android.view.View>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val v = queue.removeFirst()
            if (v is WebView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) {
                    queue.add(v.getChildAt(i))
                }
            }
        }
        return null
    }
}
