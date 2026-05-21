package com.minddump.app.util

import androidx.test.espresso.web.sugar.Web.WebInteraction
import androidx.test.espresso.web.webdriver.DriverAtoms

fun WebInteraction<*>.clearText(): WebInteraction<*> {
    return this.perform(DriverAtoms.clearElement())
}
