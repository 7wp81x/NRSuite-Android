package com.swp81x.nrsuite.core.lanscan

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanScanPlannerTest {
    @Test
    fun `parses and formats ipv4 addresses`() {
        val ip = parseIpv4("192.168.1.42")
        assertNotNull(ip)
        assertEquals("192.168.1.42", formatIpv4(ip!!))
        assertEquals(4, ipv4ToBytes(ip).size)
        assertNull(parseIpv4("192.168.1.999"))
        assertNull(parseIpv4("192.168.1"))
    }

    @Test
    fun `parses cidr and computes usable hosts`() {
        val subnet = LanIpv4Subnet.parse("192.168.1.42/24")!!
        assertEquals("192.168.1.0/24", subnet.cidr)
        assertEquals(254, subnet.hostCount)
        val hosts = subnet.usableHosts()
        assertEquals(254, hosts.size)
        assertEquals("192.168.1.1", formatIpv4(hosts.first()))
        assertEquals("192.168.1.254", formatIpv4(hosts.last()))
        assertTrue(subnet.contains(parseIpv4("192.168.1.200")!!))
        assertFalse(subnet.contains(parseIpv4("192.168.2.1")!!))
    }

    @Test
    fun `supports point to point and single host cidrs`() {
        val pointToPoint = LanIpv4Subnet.parse("10.0.0.0/31")!!
        assertEquals(2, pointToPoint.hostCount)
        assertEquals(listOf("10.0.0.0", "10.0.0.1"), pointToPoint.usableHosts().map(::formatIpv4))
        val single = LanIpv4Subnet.parse("10.0.0.7/32")!!
        assertEquals(1, single.hostCount)
        assertEquals(listOf("10.0.0.7"), single.usableHosts().map(::formatIpv4))
    }

    @Test
    fun `rejects malformed cidrs`() {
        assertNull(LanIpv4Subnet.parse(""))
        assertNull(LanIpv4Subnet.parse("192.168.1.0"))
        assertNull(LanIpv4Subnet.parse("192.168.1.0/33"))
        assertNull(LanIpv4Subnet.parse("192.168.1.0/abc"))
        assertNull(LanIpv4Subnet.parse("999.1.1.1/24"))
    }

    @Test
    fun `parses port lists and ranges`() {
        assertEquals(listOf(22, 80, 443, 8000, 8001, 8002), parseLanPortList("22, 80,443,8000-8002,22"))
        assertNull(parseLanPortList(""))
        assertNull(parseLanPortList("0,80"))
        assertNull(parseLanPortList("80-70"))
        assertNull(parseLanPortList("abc"))
        assertNull(parseLanPortList((1..200).joinToString(",")))
    }

    @Test
    fun `quick and common profiles resolve known ports`() {
        assertEquals(LAN_QUICK_PORTS, resolveLanPorts(LanScanProfile.QUICK, ""))
        assertEquals(LAN_COMMON_PORTS, resolveLanPorts(LanScanProfile.COMMON, ""))
        assertEquals(listOf(80, 8080), resolveLanPorts(LanScanProfile.CUSTOM, "8080,80"))
    }

    @Test
    fun `builds quick scan plan for slash 24`() {
        val result = buildLanScanPlan(
            subnetCidr = "192.168.1.0/24",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            timeoutMs = 400,
        )
        val plan = result.plan!!
        assertEquals(254, plan.hosts.size)
        assertEquals(LAN_QUICK_PORTS.size, plan.ports.size)
        assertEquals(254 * LAN_QUICK_PORTS.size, plan.totalProbes)
        assertEquals(400, plan.timeoutMs)
        assertEquals(DEFAULT_MAX_CONCURRENT, plan.maxConcurrent)
        assertEquals(DEFAULT_RATE_LIMIT_PER_SECOND, plan.rateLimitPerSecond)
    }

    @Test
    fun `rejects oversized subnet and probe count`() {
        val tooLarge = buildLanScanPlan("10.0.0.0/16", LanScanProfile.QUICK, "")
        assertNull(tooLarge.plan)
        assertTrue(tooLarge.error.contains("/22"))

        val tooManyProbes = buildLanScanPlan(
            "10.0.0.0/22",
            LanScanProfile.CUSTOM,
            (1..100).joinToString(","),
        )
        assertNull(tooManyProbes.plan)
        assertTrue(tooManyProbes.error.contains("65536"))
    }

    @Test
    fun `clamps timeout concurrency and rate bounds`() {
        val plan = buildLanScanPlan(
            subnetCidr = "192.168.1.0/24",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            timeoutMs = 99_999,
            maxConcurrent = 999,
            rateLimitPerSecond = 1,
        ).plan!!
        assertEquals(LAN_SCAN_MAX_TIMEOUT_MS, plan.timeoutMs)
        assertEquals(128, plan.maxConcurrent)
        assertEquals(10, plan.rateLimitPerSecond)
    }

    @Test
    fun `guesses host roles from open ports and gateway flag`() {
        assertEquals(LanHostRole.GATEWAY, guessLanHostRole(listOf(80, 443), isGateway = true))
        assertEquals(LanHostRole.CAMERA, guessLanHostRole(listOf(80, 554)))
        assertEquals(LanHostRole.PRINTER, guessLanHostRole(listOf(631, 9100)))
        assertEquals(LanHostRole.NAS, guessLanHostRole(listOf(445, 139)))
        assertEquals(LanHostRole.SERVER, guessLanHostRole(listOf(22, 443)))
        assertEquals(LanHostRole.IOT, guessLanHostRole(listOf(1883)))
        assertEquals(LanHostRole.PHONE, guessLanHostRole(listOf(62078)))
        assertEquals(LanHostRole.UNKNOWN, guessLanHostRole(emptyList()))
        assertEquals("RTSP", lanServiceName(554))
        assertEquals("TCP", lanServiceName(12345))
    }

    @Test
    fun `aggregates probe events into host results`() {
        val aggregates = linkedMapOf<Int, LanHostAggregate>()
        val ip = parseIpv4("192.168.1.20")!!
        val aggregate = LanHostAggregate(ip)
        aggregate.merge(
            LanProbeEvent(
                ip = "192.168.1.20",
                ipInt = ip,
                port = 80,
                latencyMs = 12,
                status = LanProbeStatus.OPEN,
            ),
        )
        aggregate.merge(
            LanProbeEvent(
                ip = "192.168.1.20",
                ipInt = ip,
                port = 443,
                latencyMs = 7,
                status = LanProbeStatus.OPEN,
            ),
        )
        aggregate.merge(
            LanProbeEvent(
                ip = "192.168.1.20",
                ipInt = ip,
                port = 22,
                latencyMs = 3,
                status = LanProbeStatus.REFUSED,
            ),
        )
        aggregates[ip] = aggregate
        val hosts = buildLanHostResults(aggregates, gatewayIp = "192.168.1.1")
        assertEquals(1, hosts.size)
        assertEquals(listOf(80, 443), hosts.first().openPorts)
        assertEquals(3L, hosts.first().latencyMs)
        assertFalse(hosts.first().isGateway)
    }

    @Test
    fun `topology layout is deterministic bounded and marks gateway edges`() {
        val hosts = listOf(
            LanHostResult("192.168.1.1", LanHostRole.GATEWAY, isGateway = true, openPorts = listOf(80)),
            LanHostResult("192.168.1.20", LanHostRole.SERVER, openPorts = listOf(80)),
            LanHostResult("192.168.1.30", LanHostRole.PRINTER, openPorts = listOf(9100)),
        )
        val result = LanScanResult(
            id = "scan-1",
            subnetCidr = "192.168.1.0/24",
            phoneIp = "192.168.1.50",
            gatewayIp = "192.168.1.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 254,
            totalProbes = 100,
            completedProbes = 100,
            hosts = hosts,
        )
        val layout = buildLanTopologyLayout(result)
        assertEquals(layout, buildLanTopologyLayout(result))
        assertEquals(4, layout.nodes.size) // phone + gateway + two non-gateway hosts
        assertEquals(0, layout.hiddenHostCount)
        assertTrue(layout.nodes.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(layout.edges.any { it.fromId == "phone" && it.toId == "gateway" })
        assertEquals(2, layout.edges.count { it.fromId == "gateway" })
    }

    @Test
    fun `topology caps large host sets and reports hidden count`() {
        val hosts = (1..25).map { index ->
            LanHostResult("192.168.1.${index + 10}")
        }
        val result = LanScanResult(
            id = "scan-2",
            subnetCidr = "192.168.1.0/24",
            phoneIp = "192.168.1.50",
            gatewayIp = "192.168.1.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 254,
            totalProbes = 100,
            completedProbes = 100,
            hosts = hosts,
        )
        val layout = buildLanTopologyLayout(result, maxHosts = 20)
        assertEquals(5, layout.hiddenHostCount)
        assertEquals(1 + 1 + 20, layout.nodes.size)
    }

    @Test
    fun `exports json and csv with stable fields and escaping`() {
        val result = LanScanResult(
            id = "scan-export",
            subnetCidr = "192.168.1.0/24",
            phoneIp = "192.168.1.50",
            gatewayIp = "192.168.1.1",
            startedAtMs = 100L,
            finishedAtMs = 200L,
            totalHosts = 254,
            totalProbes = 10,
            completedProbes = 10,
            hosts = listOf(
                LanHostResult(
                    ip = "192.168.1.20",
                    role = LanHostRole.SERVER,
                    hostname = "web, primary",
                    openPorts = listOf(22, 443),
                    latencyMs = 9L,
                ),
            ),
        )
        val json = JSONObject(exportLanScanJson(result))
        assertEquals("192.168.1.0/24", json.getString("subnet_cidr"))
        assertEquals(1, json.getJSONArray("hosts").length())
        val csv = exportLanScanCsv(result)
        assertTrue(csv.startsWith("ip,gateway,role,hostname,latency_ms,open_ports,services"))
        assertTrue(csv.contains("\"web, primary\""))
        assertTrue(csv.contains("22/SSH 443/HTTPS"))
    }

    @Test
    fun `ui progress fraction is bounded`() {
        assertEquals(0f, LanScanUiState().progressFraction)
        assertEquals(0.5f, LanScanUiState(totalProbes = 10, completedProbes = 5).progressFraction)
        assertEquals(1f, LanScanUiState(totalProbes = 10, completedProbes = 20).progressFraction)
    }
    @Test
    fun `custom profile starts without seeded default ports`() {
        assertEquals("", DEFAULT_CUSTOM_PORTS)
        assertNull(resolveLanPorts(LanScanProfile.CUSTOM, ""))
    }

}
