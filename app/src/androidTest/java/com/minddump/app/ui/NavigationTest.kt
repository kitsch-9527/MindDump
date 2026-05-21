package com.minddump.app.ui

import androidx.test.espresso.web.sugar.Web.onWebView
import androidx.test.espresso.web.webdriver.DriverAtoms
import androidx.test.espresso.web.webdriver.Locator
import androidx.test.espresso.web.assertion.WebViewAssertions.webMatches
import androidx.test.espresso.web.model.Atoms.getCurrentUrl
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
class NavigationTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun navigate_fromHome_toSettings() {
        // Click the settings button
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"nav-settings\"]"))
            .perform(DriverAtoms.webClick())

        // Verify settings page loaded
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"settings-page\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    @Test
    fun navigate_home_quickCaptureButtonExists() {
        // Verify quick capture button opens sheet
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-btn\"]"))
            .perform(DriverAtoms.webClick())

        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-sheet\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }
}
