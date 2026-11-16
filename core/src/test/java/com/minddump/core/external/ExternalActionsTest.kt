package com.minddump.core.external

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalActionsTest {
    @Test
    fun ids_areStable_andUnique() {
        val ids = ExternalActions.entries.map { it.id }
        assertEquals(listOf("wechat_scan", "wechat_paycode", "alipay_scan", "alipay_paycode"), ids)
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun dependentPackages_areTheWhitelistedPackages() {
        assertEquals("com.tencent.mm", ExternalActions.WECHAT_SCAN.dependentPkg)
        assertEquals("com.tencent.mm", ExternalActions.WECHAT_PAYCODE.dependentPkg)
        assertEquals("com.eg.android.AlipayGphone", ExternalActions.ALIPAY_SCAN.dependentPkg)
        assertEquals("com.eg.android.AlipayGphone", ExternalActions.ALIPAY_PAYCODE.dependentPkg)
    }

    @Test
    fun byId_returnsMatch_andNullForUnknown() {
        assertEquals(ExternalActions.WECHAT_SCAN, ExternalActions.byId("wechat_scan"))
        assertEquals(ExternalActions.ALIPAY_PAYCODE, ExternalActions.byId("alipay_paycode"))
        assertNull(ExternalActions.byId("unknown"))
        assertNull(ExternalActions.byId(""))
    }
}
