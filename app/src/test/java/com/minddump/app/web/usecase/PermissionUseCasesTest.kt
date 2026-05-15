package com.minddump.app.web.usecase

import com.minddump.service.settings.AccessibilityStatusChecker
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class PermissionUseCasesTest {

    private lateinit var accessibilityStatusChecker: AccessibilityStatusChecker
    private lateinit var permissionUseCases: PermissionUseCases

    @Before
    fun setup() {
        accessibilityStatusChecker = mockk(relaxUnitFun = true)
        permissionUseCases = PermissionUseCases(accessibilityStatusChecker)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `checkAccessibilityService delegates to checker`() {
        every { accessibilityStatusChecker.isServiceEnabled() } returns true
        assertEquals("true", permissionUseCases.checkAccessibilityService())

        every { accessibilityStatusChecker.isServiceEnabled() } returns false
        assertEquals("false", permissionUseCases.checkAccessibilityService())
    }

    @Test
    fun `checkAccessibilityService returns false on error`() {
        every { accessibilityStatusChecker.isServiceEnabled() } throws RuntimeException("fail")
        assertEquals("false", permissionUseCases.checkAccessibilityService())
    }
}
