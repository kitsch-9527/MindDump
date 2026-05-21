# Home Pull-to-Refresh Sync — Android Test Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Create Android UI tests for the home page pull-to-refresh feature using the existing MockFnsServer infrastructure, then run smoke tests on an emulator.

**Architecture:** Tests use `@HiltAndroidTest` to inject `MockFnsServer` (via `TestSyncModule`), inject FNS settings via `__mdBridge.updateSettings()` with the mock server URL, then simulate pull-to-refresh via `UiDevice.swipe()` and verify the UI state (capsule list updates, error toast visibility).

**Tech Stack:** Espresso Web, Hilt Android Testing, MockWebServer (OkHttp), UiAutomator

---

### Task 1: Create PullToRefreshTest.kt

**Files:**
- Create: `app/src/androidTest/java/com/minddump/app/ui/PullToRefreshTest.kt`
- Modify: `app/src/androidTest/java/com/minddump/app/testserver/MockFnsServer.kt` (add `resetReceivedPushes()`)
- Reference: `app/src/androidTest/java/com/minddump/app/ui/SyncFlowTest.kt` (JS injection pattern)
- Reference: `app/src/androidTest/java/com/minddump/app/testserver/FnsScenario.kt`
- Reference: `app/src/androidTest/java/com/minddump/app/TestSyncModule.kt`

- [ ] **Step 1: Add `resetReceivedPushes()` to MockFnsServer**

Add a method to clear the received push lists between test methods so each test starts clean.

```kotlin
    /** Clears all recorded push payloads. Call in @Before to avoid cross-test contamination. */
    fun resetReceivedPushes() {
        receivedPushPayloads.clear()
        receivedPushJson.clear()
    }
```

Insert this in `MockFnsServer.kt` after the `enqueueHttpResponse` method (around line 178), before the `takeHttpRequest` method.

- [ ] **Step 2: Write PullToRefreshTest.kt — full file**

```kotlin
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
     *
     * Strategy: find the WebView, get its screen coordinates,
     * then swipe from near the top downward past the PULL_THRESHOLD (60px).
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

    /**
     * Injects JavaScript into the WebView via Espresso ViewAction.
     */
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

    /**
     * Polls until [condition] returns true, with timeout.
     */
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

    /**
     * Verifies no sync-error-toast appears within [timeoutMs].
     */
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
                // If we get here, the toast element exists → error
                throw AssertionError("sync_error_toast_found")
            } catch (e: AssertionError) {
                throw e
            } catch (_: Exception) {
                // Element not visible yet — keep waiting
                Thread.sleep(300)
            }
        }
        // No error toast within timeout = success
    }

    private fun waitMillis(ms: Long) {
        Thread.sleep(ms)
    }
}
```

- [ ] **Step 3: Verify no compilation errors**

Run: `./gradlew :app:assembleDebugAndroidTest 2>&1 | tail -30`
Expected: `BUILD SUCCESSFUL`

---

### Task 2: Build Web bundle and test APK

- [ ] **Step 1: Build the Svelte frontend**

Run: `cd app/src/web && npm run build`
Expected: `build` script completes, updated files in `app/src/main/assets/web/`

- [ ] **Step 2: Build the full test APK**

Run: `./gradlew :app:assembleDebugAndroidTest`
Expected: `BUILD SUCCESSFUL` in < 3 minutes

---

### Task 3: Run smoke tests on emulator

- [ ] **Step 1: Verify emulator is available**

Run: `adb devices`
Expected: at least one device listed as `emulator-xxxx` with `device` status

- [ ] **Step 2: Run PullToRefreshTest on emulator**

Run: `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.minddump.app.ui.PullToRefreshTest`
Expected: all 3 tests pass (or at least start running)

- [ ] **Step 3: If tests fail, capture detailed output**

Run: `./gradlew :app:connectedDebugAndroidTest --info 2>&1 | tail -100`
Save output for diagnosis.

---

### Task 4: Diagnose and fix failures

- [ ] **Step 1: If any test fails, use /diagnose skill**

Analyze the failure output and apply fixes. Common failure modes:
1. **UiAutomator swipe doesn't trigger pull-to-refresh** — adjust swipe start position, steps, or distance; try `input swipe` via ADB shell or JavaScript TouchEvent injection as fallback
2. **Sync doesn't complete within timeout** — check MockFnsServer handles the protocol correctly; add logging
3. **Settings injection timing** — wait longer between injectJS and swipe
4. **Hilt test setup** — verify `@HiltAndroidTest` + `@TestInstallIn` wiring

- [ ] **Step 2: Re-run failing tests**

After fix, re-run: `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.minddump.app.ui.PullToRefreshTest`

- [ ] **Step 3: Repeat diagnose-repair-verify loop**

Continue until all 3 tests pass consistently (3 consecutive runs without flakiness).

---

## Execution Handoff

**Plan complete and saved to `docs/superpowers/plans/2026-05-21-pull-to-refresh-test.md`.**

**Two execution options:**

**1. Subagent-Driven (recommended)** — I dispatch a fresh subagent per task, review between tasks, fast iteration

**2. Inline Execution** — Execute tasks in this session using executing-plans, batch execution with checkpoints

**Which approach?**
