package com.swp81x.nrsuite.core.wifi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiSecurityPolicyTest {
    @Test
    fun openAndWepNetworksAreNotWpaCaptureCompatible() {
        assertTrue(isOpenOrWepWifiSecurity("OPEN"))
        assertTrue(isOpenOrWepWifiSecurity("open"))
        assertTrue(isOpenOrWepWifiSecurity("NONE"))
        assertTrue(isOpenOrWepWifiSecurity("WEP"))
        assertTrue(isOpenOrWepWifiSecurity("WEP-PSK"))
        assertTrue(isOpenOrWepWifiSecurity(""))
    }

    @Test
    fun wpaFamilyNetworksRemainCompatible() {
        assertFalse(isOpenOrWepWifiSecurity("WPA-PSK"))
        assertFalse(isOpenOrWepWifiSecurity("WPA2-PSK"))
        assertFalse(isOpenOrWepWifiSecurity("WPA/WPA2-PSK"))
        assertFalse(isOpenOrWepWifiSecurity("WPA3-PSK"))
        assertFalse(isOpenOrWepWifiSecurity("WPA2-ENTERPRISE"))
    }
}
