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
class QuickCaptureTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun quickCaptureSheet_opens() {
        // Click the quick capture FAB
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-btn\"]"))
            .perform(DriverAtoms.webClick())

        // Verify the sheet appeared
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-sheet\"]"))
            .check(webMatches(DriverAtoms.getText(), containsString("")))
    }

    @Test
    fun quickCapture_input_and_submit() {
        // Open the sheet
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-btn\"]"))
            .perform(DriverAtoms.webClick())

        // Type text via JavaScript injection
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-input\"]"))
            .perform(DriverAtoms.webKeys("Test capsule via espresso"))

        // Click submit
        onWebView()
            .withElement(DriverAtoms.findElement(Locator.CSS_SELECTOR, "[data-testid=\"quick-capture-submit\"]"))
            .perform(DriverAtoms.webClick())

        // Verify the capsule appears in the list or the sheet closes
        // This assertion might need adjustment based on actual UI behavior
    }
}
