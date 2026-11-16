package com.minddump.app.ui

import androidx.test.espresso.web.sugar.Web.onWebView
import androidx.test.espresso.web.webdriver.DriverAtoms
import androidx.test.espresso.web.webdriver.Locator
import androidx.test.espresso.web.assertion.WebViewAssertions.webMatches
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.minddump.app.MainActivity
import org.hamcrest.CoreMatchers.containsString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
class HomeSmokeTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun appLaunches_and_webViewRendersHome() {
        // Wait for WebView to load and check the home header is present
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"home-header\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))

        // Verify quick capture button exists（FAB 为 SVG 图标；findElement 命中即存在，textContent 为空）
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-btn\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }
}
