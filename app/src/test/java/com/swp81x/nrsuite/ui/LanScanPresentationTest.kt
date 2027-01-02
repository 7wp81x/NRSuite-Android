package com.swp81x.nrsuite.ui

import androidx.compose.ui.graphics.Color
import com.swp81x.nrsuite.core.lanscan.LanHostResult
import com.swp81x.nrsuite.core.lanscan.LanHostRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanScanPresentationTest {
    @Test
    fun `role colors match the agreed topology and pill mapping`() {
        assertEquals(Color(0xFFFBBF24), lanRoleColor(LanHostRole.GATEWAY))
        assertEquals(Color(0xFFFB923C), lanRoleColor(LanHostRole.ROUTER))
        assertEquals(Color(0xFFA3E635), lanRoleColor(LanHostRole.SERVER))
        assertEquals(Color(0xFFFB7185), lanRoleColor(LanHostRole.CAMERA))
        assertEquals(Color(0xFF2DD4BF), lanRoleColor(LanHostRole.PRINTER))
        assertEquals(Color(0xFF818CF8), lanRoleColor(LanHostRole.NAS))
        assertEquals(Color(0xFF22D3EE), lanRoleColor(LanHostRole.PHONE))
        assertEquals(Color(0xFFE879F9), lanRoleColor(LanHostRole.IOT))
        assertEquals(Color(0xFF94A3B8), lanRoleColor(LanHostRole.UNKNOWN))
    }

    @Test
    fun `role pill labels are concise and unknown is not uppercase spam`() {
        assertEquals("Gateway", lanHostRolePillLabel(LanHostRole.GATEWAY))
        assertEquals("Camera", lanHostRolePillLabel(LanHostRole.CAMERA))
        assertEquals("NAS", lanHostRolePillLabel(LanHostRole.NAS))
        assertEquals("IoT", lanHostRolePillLabel(LanHostRole.IOT))
        assertEquals("Unknown", lanHostRolePillLabel(LanHostRole.UNKNOWN))
        assertTrue(lanHostRolePillLabel(LanHostRole.UNKNOWN) != "UNKNOWN")
    }

    @Test
    fun `host port summary is compact and avoids verbose sentences`() {
        val withPorts = LanHostResult("192.168.1.10", openPorts = listOf(22, 80, 443))
        assertEquals("22 SSH · 80 HTTP · 443 HTTPS", lanHostPortsSummary(withPorts))
        assertEquals("3 ports", lanHostPortCountLabel(withPorts.openPorts.size))
        val noPorts = LanHostResult("192.168.1.11")
        assertEquals("No open ports", lanHostPortsSummary(noPorts))
        assertEquals("1 port", lanHostPortCountLabel(1))
    }

    @Test
    fun `topology filters match host presentation semantics`() {
        val hosts = listOf(
            LanHostResult("192.168.1.1", LanHostRole.GATEWAY, isGateway = true, openPorts = listOf(80)),
            LanHostResult("192.168.1.2", LanHostRole.SERVER, openPorts = listOf(443)),
            LanHostResult("192.168.1.3", LanHostRole.UNKNOWN),
            LanHostResult("192.168.1.4", LanHostRole.CAMERA, openPorts = listOf(554)),
        )
        assertEquals(hosts, filterLanHosts(hosts, LanTopologyFilter.ALL))
        assertEquals(listOf("192.168.1.1", "192.168.1.2", "192.168.1.4"), filterLanHosts(hosts, LanTopologyFilter.WITH_PORTS).map { it.ip })
        assertEquals(listOf("192.168.1.1"), filterLanHosts(hosts, LanTopologyFilter.GATEWAY).map { it.ip })
        assertEquals(listOf("192.168.1.2"), filterLanHosts(hosts, LanTopologyFilter.SERVER).map { it.ip })
        assertEquals(listOf("192.168.1.4"), filterLanHosts(hosts, LanTopologyFilter.CAMERA).map { it.ip })
        assertEquals(listOf("192.168.1.3"), filterLanHosts(hosts, LanTopologyFilter.UNKNOWN).map { it.ip })
    }
}
