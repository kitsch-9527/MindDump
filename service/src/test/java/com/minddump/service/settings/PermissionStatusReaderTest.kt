package com.minddump.service.settings

import com.minddump.service.a11y.recovery.model.AccessibilityHealthSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionStatusReaderTest {

    @Test
    fun `all granted items report none action`() {
        val reader = reader(
            apiLevel = 34,
            probes = FakeProbes().apply {
                permissions += RECORD_AUDIO
                permissions += CAMERA
                permissions += POST_NOTIFICATIONS
                accessibility = healthyAccessibility()
                notificationsEnabled = true
                exactAlarms = true
                fullScreenIntent = true
                overlays = true
                autostart = AutostartCheckResult(
                    AutostartPermissionStatus.LIKELY_ALLOWED,
                    canOpenAutostartSettings = true,
                )
            },
        )

        val snapshot = reader.read()

        assertEquals(8, snapshot.items.size)
        assertEquals(PermissionState.GRANTED, snapshot.item(PermissionId.MICROPHONE).state)
        assertEquals(PermissionAction.NONE, snapshot.item(PermissionId.MICROPHONE).action)
        assertEquals(PermissionState.GRANTED, snapshot.item(PermissionId.ACCESSIBILITY).state)
    }

    @Test
    fun `all granted reports accessibility granted when snapshot healthy`() {
        val reader = reader(
            apiLevel = 34,
            probes = FakeProbes().apply {
                permissions += RECORD_AUDIO
                permissions += CAMERA
                permissions += POST_NOTIFICATIONS
                accessibility = healthyAccessibility()
                notificationsEnabled = true
                exactAlarms = true
                fullScreenIntent = true
                overlays = true
            },
        )

        val accessibility = reader.read(PermissionId.ACCESSIBILITY)

        assertEquals(PermissionState.GRANTED, accessibility.state)
        assertTrue(accessibility.granted)
        assertEquals(PermissionAction.NONE, accessibility.action)
    }

    @Test
    fun `accessibility service disabled maps to denied with settings action`() {
        val reader = reader(
            probes = FakeProbes().apply {
                accessibility = healthyAccessibility(serviceEnabled = false)
            },
        )

        val item = reader.read(PermissionId.ACCESSIBILITY)

        assertEquals(PermissionState.DENIED, item.state)
        assertFalse(item.granted)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
        assertEquals(PermissionSettingsAction.ACCESSIBILITY, item.settingsAction)
        assertEquals(PermissionDetail.A11Y_SERVICE_DISABLED, item.detail)
    }

    @Test
    fun `accessibility enabled without key filter maps to needs attention`() {
        val reader = reader(
            probes = FakeProbes().apply {
                accessibility = healthyAccessibility(canFilterKeyEvents = false)
            },
        )

        val item = reader.read(PermissionId.ACCESSIBILITY)

        assertEquals(PermissionState.NEEDS_ATTENTION, item.state)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
        assertEquals(PermissionDetail.A11Y_KEY_FILTER_MISSING, item.detail)
    }

    @Test
    fun `runtime permission denied requests dialog`() {
        val reader = reader(probes = FakeProbes())

        val item = reader.read(PermissionId.MICROPHONE)

        assertEquals(PermissionState.DENIED, item.state)
        assertEquals(PermissionAction.REQUEST, item.action)
        assertEquals(null, item.settingsAction)
        assertEquals(PermissionDetail.MICROPHONE_DENIED, item.detail)
    }

    @Test
    fun `runtime permission permanently denied opens app details`() {
        val history = FakeHistory(permanent = mutableSetOf(PermissionId.MICROPHONE))
        val reader = reader(probes = FakeProbes(), history = history)

        val item = reader.read(PermissionId.MICROPHONE)

        assertEquals(PermissionState.PERMANENTLY_DENIED, item.state)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
        assertEquals(PermissionSettingsAction.APP_DETAILS, item.settingsAction)
    }

    @Test
    fun `notifications runtime denied on api 33 requests permission`() {
        val reader = reader(apiLevel = 33, probes = FakeProbes(apiLevel = 33))

        val item = reader.read(PermissionId.NOTIFICATIONS)

        assertEquals(PermissionState.DENIED, item.state)
        assertEquals(PermissionAction.REQUEST, item.action)
        assertEquals(PermissionDetail.NOTIFICATIONS_RUNTIME_DENIED, item.detail)
    }

    @Test
    fun `notifications app disabled opens notification settings`() {
        val reader = reader(
            apiLevel = 34,
            probes = FakeProbes(apiLevel = 34).apply {
                permissions += POST_NOTIFICATIONS
                notificationsEnabled = false
            },
        )

        val item = reader.read(PermissionId.NOTIFICATIONS)

        assertEquals(PermissionState.DISABLED, item.state)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
        assertEquals(PermissionSettingsAction.NOTIFICATION, item.settingsAction)
        assertEquals(PermissionDetail.NOTIFICATIONS_APP_DISABLED, item.detail)
    }

    @Test
    fun `notification channel blocked is disabled`() {
        val reader = reader(
            apiLevel = 34,
            probes = FakeProbes(apiLevel = 34).apply {
                permissions += POST_NOTIFICATIONS
                notificationsEnabled = true
                channelBlocked = true
            },
        )

        val item = reader.read(PermissionId.NOTIFICATIONS)

        assertEquals(PermissionState.DISABLED, item.state)
        assertEquals(PermissionDetail.NOTIFICATION_CHANNEL_BLOCKED, item.detail)
    }

    @Test
    fun `exact alarm denied on api 31 opens exact alarm settings`() {
        val reader = reader(
            apiLevel = 31,
            probes = FakeProbes(apiLevel = 31).apply { exactAlarms = false },
        )

        val item = reader.read(PermissionId.EXACT_ALARM)

        assertEquals(PermissionState.DENIED, item.state)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
        assertEquals(PermissionSettingsAction.EXACT_ALARM, item.settingsAction)
        assertEquals(PermissionDetail.EXACT_ALARM_DENIED, item.detail)
    }

    @Test
    fun `exact alarm is not applicable before api 31`() {
        val reader = reader(
            apiLevel = 30,
            probes = FakeProbes(apiLevel = 30).apply { exactAlarms = false },
        )

        val item = reader.read(PermissionId.EXACT_ALARM)

        assertEquals(PermissionState.NOT_APPLICABLE, item.state)
        assertTrue(item.granted)
        assertEquals(PermissionAction.NONE, item.action)
    }

    @Test
    fun `full screen intent is not applicable before api 34`() {
        val reader = reader(
            apiLevel = 33,
            probes = FakeProbes(apiLevel = 33).apply { fullScreenIntent = false },
        )

        val item = reader.read(PermissionId.FULL_SCREEN_INTENT)

        assertEquals(PermissionState.NOT_APPLICABLE, item.state)
        assertTrue(item.granted)
    }

    @Test
    fun `overlay denied opens overlay settings`() {
        val reader = reader(
            probes = FakeProbes().apply { overlays = false },
        )

        val item = reader.read(PermissionId.OVERLAY)

        assertEquals(PermissionState.DENIED, item.state)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
        assertEquals(PermissionSettingsAction.OVERLAY, item.settingsAction)
    }

    @Test
    fun `autostart needs attention does not fake granted`() {
        val reader = reader(
            probes = FakeProbes().apply {
                autostart = AutostartCheckResult(
                    AutostartPermissionStatus.NEEDS_ATTENTION,
                    canOpenAutostartSettings = true,
                )
            },
        )

        val item = reader.read(PermissionId.AUTOSTART)

        assertEquals(PermissionState.NEEDS_ATTENTION, item.state)
        assertFalse(item.granted)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
    }

    @Test
    fun `autostart likely allowed stays unknown`() {
        val reader = reader(
            probes = FakeProbes().apply {
                autostart = AutostartCheckResult(
                    AutostartPermissionStatus.LIKELY_ALLOWED,
                    canOpenAutostartSettings = true,
                )
            },
        )

        val item = reader.read(PermissionId.AUTOSTART)

        assertEquals(PermissionState.UNKNOWN, item.state)
        assertEquals(PermissionAction.OPEN_SETTINGS, item.action)
    }

    @Test
    fun `read subset returns only requested ids in order`() {
        val reader = reader(probes = FakeProbes())

        val snapshot = reader.read(
            listOf(PermissionId.CAMERA, PermissionId.MICROPHONE),
        )

        assertEquals(
            listOf(PermissionId.CAMERA, PermissionId.MICROPHONE),
            snapshot.items.map { it.id },
        )
    }

    @Test
    fun `snapshot uses injected clock`() {
        val reader = reader(
            probes = FakeProbes(),
            nowMillis = { 123456789L },
        )

        assertEquals(123456789L, reader.read().checkedAt)
    }

    private fun reader(
        apiLevel: Int = 34,
        probes: FakeProbes = FakeProbes(apiLevel),
        history: RuntimePermissionHistory = FakeHistory(),
        nowMillis: () -> Long = { 1_700_000_000_000L },
    ): PermissionStatusReader = PermissionStatusReader(
        probes = probes.apply { this.apiLevel = apiLevel },
        history = history,
        nowMillis = nowMillis,
    )

    private fun PermissionSnapshot.item(id: PermissionId): PermissionStatus =
        items.first { it.id == id }

    private fun healthyAccessibility(
        serviceEnabled: Boolean = true,
        canFilterKeyEvents: Boolean = true,
        globalEnabled: Boolean = true,
    ) = AccessibilityHealthSnapshot(
        serviceEnabled = serviceEnabled,
        canFilterKeyEvents = canFilterKeyEvents,
        accessibilityGlobalEnabled = globalEnabled,
        evaluatedAtMillis = 0L,
    )

    private class FakeProbes(
        override var apiLevel: Int = 34,
    ) : PermissionProbes {
        val permissions = mutableSetOf<String>()
        var accessibility: AccessibilityHealthSnapshot = AccessibilityHealthSnapshot(
            serviceEnabled = true,
            canFilterKeyEvents = true,
            accessibilityGlobalEnabled = true,
            evaluatedAtMillis = 0L,
        )
        var notificationsEnabled: Boolean = true
        var channelBlocked: Boolean? = null
        var exactAlarms: Boolean = true
        var fullScreenIntent: Boolean = true
        var overlays: Boolean = true
        var autostart: AutostartCheckResult = AutostartCheckResult(
            AutostartPermissionStatus.LIKELY_ALLOWED,
            canOpenAutostartSettings = true,
        )

        override fun hasPermission(permission: String): Boolean =
            permission in permissions

        override fun accessibilitySnapshot(): AccessibilityHealthSnapshot = accessibility

        override fun areNotificationsEnabled(): Boolean = notificationsEnabled

        override fun notificationChannelBlocked(): Boolean? = channelBlocked

        override fun canScheduleExactAlarms(): Boolean = exactAlarms

        override fun canUseFullScreenIntent(): Boolean = fullScreenIntent

        override fun canDrawOverlays(): Boolean = overlays

        override fun autostart(): AutostartCheckResult = autostart
    }

    private class FakeHistory(
        var requested: MutableSet<PermissionId> = mutableSetOf(),
        var permanent: MutableSet<PermissionId> = mutableSetOf(),
    ) : RuntimePermissionHistory {
        override fun hasRequested(id: PermissionId): Boolean = id in requested

        override fun isPermanentlyDenied(id: PermissionId): Boolean = id in permanent

        override fun markRequested(id: PermissionId) {
            requested += id
        }

        override fun recordResult(
            id: PermissionId,
            granted: Boolean,
            showRationale: Boolean,
            wasRequestedBefore: Boolean,
        ) {
            requested += id
            if (!granted && !showRationale && wasRequestedBefore) permanent += id
            if (granted || showRationale) permanent -= id
        }

        override fun clearPermanent(id: PermissionId) {
            permanent -= id
        }
    }

    private companion object {
        const val RECORD_AUDIO = "android.permission.RECORD_AUDIO"
        const val CAMERA = "android.permission.CAMERA"
        const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
    }
}
