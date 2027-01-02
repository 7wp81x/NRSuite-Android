package com.swp81x.nrsuite.core.lanscan

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.roundToInt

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
    fun `parses full range last octet shorthand and third octet range`() {
        val full = parseLanTargets("192.168.1.10-192.168.1.50")
        assertTrue(full.isSuccess)
        assertEquals(41, full.hosts.size)
        assertEquals("192.168.1.10", formatIpv4(full.hosts.first()))
        assertEquals("192.168.1.50", formatIpv4(full.hosts.last()))
        assertEquals(1, full.rangeCount)

        val shorthand = parseLanTargets("192.168.1.10-50")
        assertTrue(shorthand.isSuccess)
        assertEquals(41, shorthand.hosts.size)
        assertEquals("192.168.1.10", formatIpv4(shorthand.hosts.first()))
        assertEquals("192.168.1.50", formatIpv4(shorthand.hosts.last()))

        val thirdOctet = parseLanTargets("192.168.0-225.1")
        assertTrue(thirdOctet.isSuccess)
        assertEquals(226, thirdOctet.hosts.size)
        assertEquals("192.168.0.1", formatIpv4(thirdOctet.hosts.first()))
        assertEquals("192.168.1.1", formatIpv4(thirdOctet.hosts[1]))
        assertEquals("192.168.225.1", formatIpv4(thirdOctet.hosts.last()))
        assertEquals(1, thirdOctet.rangeCount)
        assertEquals("226 hosts", thirdOctet.summary)
    }

    @Test
    fun `parses cidr single ip and multi-entry newline input`() {
        val cidr = parseLanTargets("192.168.1.0/24")
        assertTrue(cidr.isSuccess)
        assertEquals(254, cidr.hosts.size)

        val single = parseLanTargets("10.0.0.5")
        assertTrue(single.isSuccess)
        assertEquals(listOf("10.0.0.5"), single.hosts.map(::formatIpv4))

        val multi = parseLanTargets("192.168.1.0/30, 192.168.1.1-3\n10.0.0.5")
        assertTrue(multi.isSuccess)
        assertEquals(
            listOf("10.0.0.5", "192.168.1.1", "192.168.1.2", "192.168.1.3"),
            multi.hosts.map(::formatIpv4),
        )
        assertEquals(2, multi.rangeCount)
        assertEquals("4 hosts from 2 ranges", multi.summary)
    }

    @Test
    fun `merges overlapping and adjacent ranges and sorts unsigned`() {
        val merged = parseLanTargets("192.168.1.10-12, 192.168.1.13-15")
        assertTrue(merged.isSuccess)
        assertEquals(6, merged.hosts.size)
        assertEquals(1, merged.rangeCount)
        assertEquals("6 hosts", merged.summary)

        val acrossHighBit = parseLanTargets("127.255.255.254-128.0.0.1")
        assertTrue(acrossHighBit.isSuccess)
        assertEquals(
            listOf("127.255.255.254", "127.255.255.255", "128.0.0.0", "128.0.0.1"),
            acrossHighBit.hosts.map(::formatIpv4),
        )
    }

    @Test
    fun `rejects invalid reversed and oversized target specs`() {
        assertTrue(parseLanTargets("").error.contains("at least one"))
        assertTrue(parseLanTargets("192.168.1.50-10").error.contains("must not exceed"))
        assertTrue(parseLanTargets("192.168.1.50-192.168.1.10").error.contains("must not exceed"))
        assertTrue(parseLanTargets("192.168.225-0.1").error.contains("must not exceed"))
        assertTrue(parseLanTargets("192.168.1.256").error.contains("Invalid IPv4"))
        assertTrue(parseLanTargets("192.168.1.0/33").error.contains("0-32"))
        assertTrue(parseLanTargets("192.168.1.10-abc").error.isNotBlank())
        assertTrue(parseLanTargets("10.0.0.0/15").error.contains("65536"))
    }

    @Test
    fun `removes hard slash 22 prefix limit while retaining host and probe caps`() {
        val slash19 = buildLanScanPlan("192.168.0.0/19", LanScanProfile.QUICK, "")
        val plan = slash19.plan
        assertNotNull(plan)
        assertEquals(8190, plan!!.hosts.size)
        assertEquals(8190 * LAN_QUICK_PORTS.size, plan.totalProbes)

        val slash16Quick = buildLanScanPlan("10.0.0.0/16", LanScanProfile.QUICK, "")
        assertNotNull(slash16Quick.plan)
        assertEquals(65_534, slash16Quick.plan!!.hosts.size)
        assertEquals(65_534 * LAN_QUICK_PORTS.size, slash16Quick.plan!!.totalProbes)

        val overProbeCap = buildLanScanPlan("10.0.0.0/16", LanScanProfile.COMMON, "")
        assertNull(overProbeCap.plan)
        assertTrue(overProbeCap.error.contains("$LAN_SCAN_MAX_PROBES"))
    }

    @Test
    fun `discovery first permits large common-profile plans and reports discovery probes`() {
        val plan = buildLanScanPlan(
            subnetCidr = "10.0.0.0/16",
            profile = LanScanProfile.COMMON,
            customPortsInput = "",
            discoveryFirst = true,
        ).plan
        assertNotNull(plan)
        assertTrue(plan!!.discoveryFirst)
        assertEquals(65_534 * LAN_DISCOVERY_PORTS.size, plan.discoveryProbes)
        assertTrue(plan.isLargeTarget)
    }

    @Test
    fun `estimates and formats scan durations`() {
        assertEquals(0L, estimateLanScanDurationMs(0, 200))
        assertEquals(9_000L, estimateLanScanDurationMs(1771, 200))
        assertEquals(2_000L, estimateLanScanDurationMs(201, 200))
        assertEquals("9s", formatLanScanDuration(9_000L))
        assertEquals("1m 5s", formatLanScanDuration(65_000L))
        assertEquals("1h 5m", formatLanScanDuration(3_900_000L))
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
        assertEquals("254 hosts", plan.targetSummary)
        assertEquals("192.168.1.0/24", plan.targetExpression)
        assertEquals(254, plan.hosts.size)
        assertEquals(LAN_QUICK_PORTS.size, plan.ports.size)
        assertEquals(254 * LAN_QUICK_PORTS.size, plan.totalProbes)
        assertEquals(400, plan.timeoutMs)
        assertEquals(DEFAULT_MAX_CONCURRENT, plan.maxConcurrent)
        assertEquals(DEFAULT_RATE_LIMIT_PER_SECOND, plan.rateLimitPerSecond)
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
    fun `aggregates probe events into host results and tracks responders`() {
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
        assertTrue(aggregate.responded)

        val refusedOnly = LanHostAggregate(parseIpv4("192.168.1.21")!!)
        refusedOnly.merge(
            LanProbeEvent(
                ip = "192.168.1.21",
                ipInt = refusedOnly.ipInt,
                port = 80,
                latencyMs = 8,
                status = LanProbeStatus.REFUSED,
            ),
        )
        assertTrue(refusedOnly.responded)
        assertTrue(refusedOnly.openPorts.isEmpty())
    }

    @Test
    fun `topology layout is deterministic includes every host and marks gateway edges`() {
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
        assertEquals("192.168.1.1", layout.nodes.first { it.isGateway }.hostIp)
    }

    @Test
    fun `topology renders all 97 hosts without a 20-host cap`() {
        val hosts = (1..97).map { index ->
            LanHostResult(
                ip = "192.168.1.${index + 10}",
                role = if (index % 3 == 0) LanHostRole.SERVER else LanHostRole.UNKNOWN,
                openPorts = if (index % 2 == 0) listOf(80) else emptyList(),
            )
        }
        val result = LanScanResult(
            id = "scan-97",
            subnetCidr = "192.168.1.0/24",
            phoneIp = "192.168.1.104",
            gatewayIp = "192.168.1.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 254,
            totalProbes = 100,
            completedProbes = 100,
            hosts = hosts,
        )
        val layout = buildLanTopologyLayout(result)
        assertEquals(0, layout.hiddenHostCount)
        assertEquals(1 + 1 + 97, layout.nodes.size)
        assertEquals(97, layout.edges.count { it.fromId == "gateway" })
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
    @Test
    fun `preserves target groups and classifies on-link versus routed private targets`() {
        val parsed = parseLanTargets("192.168.0.0/30, 192.168.8.0/30\n192.168.50.1")
        assertTrue(parsed.isSuccess)
        assertEquals(3, parsed.groups.size)
        assertEquals("192.168.0.0/30", parsed.groups[0].label)
        assertEquals("192.168.8.0/30", parsed.groups[1].label)
        assertEquals("192.168.50.1", parsed.groups[2].label)

        val classified = classifyLanTargetGroups(
            groups = parsed.groups,
            localSubnetCidr = "192.168.0.0/24",
            networkAvailable = true,
        )
        assertEquals(LanRouteClass.ON_LINK, classified[0].routeClass)
        assertEquals(LanRouteClass.ROUTED_PRIVATE, classified[1].routeClass)
        assertEquals(LanRouteClass.ROUTED_PRIVATE, classified[2].routeClass)
    }

    @Test
    fun `weighted role heuristics avoid classifying generic web ports as server`() {
        assertEquals(LanHostRole.UNKNOWN, guessLanHostRole(listOf(80, 443)))
        assertEquals(LanHostRole.SERVER, guessLanHostRole(listOf(22, 443)))
        assertEquals(LanHostRole.CAMERA, guessLanHostRole(listOf(80, 554)))
        assertEquals(LanHostRole.PRINTER, guessLanHostRole(listOf(80, 9100)))
        assertEquals(LanHostRole.IOT, guessLanHostRole(listOf(80, 1883)))
        assertEquals(LanHostRole.PHONE, guessLanHostRole(listOf(62078)))
    }

    @Test
    fun `filters hosts by open-port inclusion rules`() {
        val hosts = listOf(
            LanHostResult("192.168.1.1", openPorts = emptyList()),
            LanHostResult("192.168.1.2", openPorts = listOf(80)),
            LanHostResult("192.168.1.3", openPorts = listOf(554, 80)),
        )
        assertEquals(2, filterLanHostsByOpenPortRule(hosts, true, emptyList()).size)
        assertEquals(
            listOf("192.168.1.3"),
            filterLanHostsByOpenPortRule(hosts, false, listOf(554)).map { it.ip },
        )
        assertEquals(3, filterLanHostsByOpenPortRule(hosts, false, emptyList()).size)
    }

    @Test
    fun `builds private route subnet candidates and excludes public and duplicate hops`() {
        val hops = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!),
            LanRouteHop(2, "192.168.8.1", parseIpv4("192.168.8.1")!!),
            LanRouteHop(3, "8.8.8.8", parseIpv4("8.8.8.8")!!),
            LanRouteHop(4),
            LanRouteHop(5, "192.168.8.1", parseIpv4("192.168.8.1")!!),
        )
        val classified = hops.map { classifyRouteHop(it, "192.168.0.0/24") }
        assertEquals(LanRouteClass.ON_LINK, classified[0].routeClass)
        assertEquals(LanRouteClass.ROUTED_PRIVATE, classified[1].routeClass)
        assertEquals(LanRouteClass.PUBLIC, classified[2].routeClass)
        assertEquals(LanRouteClass.UNKNOWN, classified[3].routeClass)

        val candidates = buildPrivateSubnetCandidates(classified, "192.168.0.0/24")
        assertEquals(listOf("192.168.0.0/24", "192.168.8.0/24"), candidates.map { it.cidr })
        assertEquals(LanRouteClass.ON_LINK, candidates[0].routeClass)
        assertEquals(LanRouteClass.ROUTED_PRIVATE, candidates[1].routeClass)
    }

    @Test
    fun `topology separates multiple subnet groups into clusters with routed edges`() {
        val g1 = LanTargetGroup(
            id = "g1",
            label = "192.168.0.0/24",
            hosts = listOf(parseIpv4("192.168.0.10")!!, parseIpv4("192.168.0.11")!!),
            subnetCidr = "192.168.0.0/24",
            routeClass = LanRouteClass.ON_LINK,
        )
        val g2 = LanTargetGroup(
            id = "g2",
            label = "192.168.50.0/24",
            hosts = listOf(parseIpv4("192.168.50.10")!!, parseIpv4("192.168.50.11")!!),
            subnetCidr = "192.168.50.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
        )
        val hosts = (g1.hosts + g2.hosts).map { ipInt ->
            LanHostResult(
                ip = formatIpv4(ipInt),
                subnetGroupId = if (g1.hosts.contains(ipInt)) g1.id else g2.id,
                subnetLabel = if (g1.hosts.contains(ipInt)) g1.label else g2.label,
            )
        }
        val result = LanScanResult(
            id = "multi-subnet",
            subnetCidr = "192.168.0.0/24, 192.168.50.0/24",
            phoneIp = "192.168.0.100",
            gatewayIp = "192.168.0.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 4,
            totalProbes = 4,
            completedProbes = 4,
            hosts = hosts,
            targetGroups = listOf(g1, g2),
        )
        val layout = buildLanTopologyLayout(result)
        // Subnets are captions now, not intermediate graph nodes. Hosts connect
        // directly to the gateway/hop, and the local ON_LINK group folds into
        // the gateway.
        assertEquals(0, layout.nodes.count { it.isCluster })
        assertEquals(4, layout.nodes.count { !it.isPhone && !it.isGateway })
        assertTrue(layout.groupLabels.any { it.groupId == "g2" && it.label == "192.168.50.0/24" })
        assertTrue(layout.edges.any { it.fromId == "gateway" && it.toId == "host-192.168.50.10" && it.kind == LanTopologyEdgeKind.ROUTED })
        assertTrue(layout.edges.any { it.fromId == "gateway" && it.toId == "host-192.168.0.10" && it.kind == LanTopologyEdgeKind.LOCAL })
        assertEquals(0, layout.hiddenHostCount)
    }

    @Test
    fun `route topology preserves hop chain and subnet ancestry when host filter removes other hosts`() {
        val g0 = LanTargetGroup(
            id = "g0",
            label = "192.168.0.0/24",
            hosts = listOf(parseIpv4("192.168.0.10")!!),
            subnetCidr = "192.168.0.0/24",
            routeClass = LanRouteClass.ON_LINK,
            viaHopIp = "192.168.0.1",
            hopIndex = 1,
        )
        val g8 = LanTargetGroup(
            id = "g8",
            label = "192.168.8.0/24",
            hosts = listOf(parseIpv4("192.168.8.10")!!),
            subnetCidr = "192.168.8.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
            viaHopIp = "192.168.8.1",
            hopIndex = 2,
        )
        val g50 = LanTargetGroup(
            id = "g50",
            label = "192.168.50.0/24",
            hosts = listOf(parseIpv4("192.168.50.10")!!),
            subnetCidr = "192.168.50.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
            viaHopIp = "192.168.50.1",
            hopIndex = 3,
        )
        // Simulate a camera-only filter: only one host remains in the result,
        // while all target groups and route hops must stay visible.
        val cameraHost = LanHostResult(
            ip = "192.168.50.10",
            role = LanHostRole.CAMERA,
            subnetGroupId = g50.id,
            subnetLabel = g50.label,
        )
        val routeHops = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ON_LINK),
            LanRouteHop(2, "192.168.8.1", parseIpv4("192.168.8.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
            LanRouteHop(3, "192.168.50.1", parseIpv4("192.168.50.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
        )
        val result = LanScanResult(
            id = "route-filtered",
            subnetCidr = "192.168.0.0/24, 192.168.8.0/24, 192.168.50.0/24",
            phoneIp = "192.168.0.100",
            gatewayIp = "192.168.0.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 3,
            totalProbes = 3,
            completedProbes = 3,
            hosts = listOf(cameraHost),
            targetGroups = listOf(g0, g8, g50),
            routeHops = routeHops,
        )
        val layout = buildLanTopologyLayout(result)
        assertTrue(layout.nodes.any { it.id == "hop-1" })
        assertTrue(layout.nodes.any { it.id == "hop-2" })
        assertTrue(layout.nodes.any { it.id == "hop-3" })
        assertTrue(layout.nodes.none { it.isCluster })
        assertEquals("192.168.50.0/24", layout.nodes.first { it.id == "hop-3" }.networkLabel)
        assertEquals("192.168.8.0/24", layout.nodes.first { it.id == "hop-2" }.networkLabel)
        assertEquals("192.168.0.0/24", layout.nodes.first { it.id == "hop-1" }.networkLabel)
        assertTrue(layout.groupLabels.isEmpty())
        assertTrue(layout.edges.any { it.fromId == "hop-2" && it.toId == "hop-3" })
        assertTrue(layout.edges.any { it.fromId == "hop-3" && it.toId == "host-192.168.50.10" })
        assertFalse(layout.edges.any { it.fromId == "gateway" && it.toId == "host-192.168.50.10" })
    }

    @Test
    fun `required ports merge into scan ports and port ranges accept spaced hyphens`() {
        assertEquals(listOf(8000, 8001), parseLanPortList("8000 - 8001"))
        val missingInProfile = buildLanScanPlan(
            subnetCidr = "192.168.1.0/30",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            requireOpenPortsEnabled = true,
            requiredPortsInput = "12345",
        ).plan!!
        assertTrue(12345 in missingInProfile.ports)
        assertEquals(listOf(12345), missingInProfile.requiredPorts)
        assertTrue(12345 in missingInProfile.discoveryPorts)

        val emptyRequired = buildLanScanPlan(
            subnetCidr = "192.168.1.0/30",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            requireOpenPortsEnabled = true,
            requiredPortsInput = "",
        )
        assertNull(emptyRequired.plan)
        assertTrue(emptyRequired.error.contains("at least one required port", ignoreCase = true))

        val valid = buildLanScanPlan(
            subnetCidr = "192.168.1.0/30",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            requireOpenPortsEnabled = true,
            requiredPortsInput = "80",
            onlyHostsWithOpenPorts = true,
        ).plan!!
        assertTrue(valid.onlyHostsWithOpenPorts)
        assertEquals(listOf(80), valid.requiredPorts)
    }

    @Test
    fun `route candidates are capped and plan groups are classified`() {
        val hops = (1..10).map { index ->
            val ip = parseIpv4("192.168.$index.1")!!
            LanRouteHop(index, formatIpv4(ip), ip)
        }
        val candidates = buildPrivateSubnetCandidates(hops, maxCandidates = 6)
        assertEquals(6, candidates.size)
        assertEquals("192.168.1.0/24", candidates.first().cidr)

        val plan = buildLanScanPlan(
            subnetCidr = "192.168.0.0/30, 192.168.50.0/30",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            localSubnetCidr = "192.168.0.0/24",
            networkAvailable = true,
        ).plan!!
        assertEquals(2, plan.targetGroups.size)
        assertEquals(LanRouteClass.ON_LINK, plan.targetGroups[0].routeClass)
        assertEquals(LanRouteClass.ROUTED_PRIVATE, plan.targetGroups[1].routeClass)
    }

    @Test
    fun `repeated hop ip stays distinct and parent lookup uses hop number`() {
        val gLocal = LanTargetGroup(
            id = "g0",
            label = "192.168.0.0/24",
            hosts = listOf(parseIpv4("192.168.0.10")!!),
            subnetCidr = "192.168.0.0/24",
            routeClass = LanRouteClass.ON_LINK,
            viaHopIp = "192.168.0.1",
            hopIndex = 1,
        )
        val gDup = LanTargetGroup(
            id = "gdup",
            label = "192.168.99.0/24",
            hosts = listOf(parseIpv4("192.168.99.10")!!),
            subnetCidr = "192.168.99.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
            viaHopIp = "192.168.0.1",
            hopIndex = 3,
        )
        val routeHops = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ON_LINK),
            LanRouteHop(2, "10.0.0.1", parseIpv4("10.0.0.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
            LanRouteHop(3, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
        )
        val result = LanScanResult(
            id = "duplicate-hop",
            subnetCidr = "192.168.0.0/24, 192.168.99.0/24",
            phoneIp = "192.168.0.138",
            gatewayIp = "192.168.0.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 2,
            totalProbes = 2,
            completedProbes = 2,
            hosts = listOf(
                LanHostResult("192.168.0.10", subnetGroupId = gLocal.id, subnetLabel = gLocal.label),
                LanHostResult("192.168.99.10", subnetGroupId = gDup.id, subnetLabel = gDup.label),
            ),
            targetGroups = listOf(gLocal, gDup),
            routeHops = routeHops,
        )
        val layout = buildLanTopologyLayout(result)
        val hop1 = layout.nodes.first { it.id == "hop-1" }
        val hop3 = layout.nodes.first { it.id == "hop-3" }
        assertEquals(1, hop1.hopNumber)
        assertEquals(3, hop3.hopNumber)
        assertEquals("192.168.0.1", hop1.label)
        assertEquals("192.168.0.1", hop3.label)
        assertTrue(hop1.subtitle.contains("repeated"))
        assertTrue(hop3.subtitle.contains("repeated"))
        // The group explicitly tied to hop 3 must connect directly to hop 3,
        // not hop 1, merely because both hops share the same IP address.
        assertTrue(layout.edges.any { it.fromId == "hop-3" && it.toId == "host-192.168.99.10" })
        assertFalse(layout.edges.any { it.fromId == "hop-1" && it.toId == "host-192.168.99.10" })
        assertEquals("192.168.99.0/24", hop3.networkLabel)
        assertTrue(layout.groupLabels.isEmpty())
    }

    @Test
    fun `radial layout orbits local hosts around gateway hop and spaces route hops by ring radii`() {
        val gLocal = LanTargetGroup(
            id = "g0",
            label = "192.168.0.0/24",
            hosts = listOf(parseIpv4("192.168.0.10")!!, parseIpv4("192.168.0.11")!!),
            subnetCidr = "192.168.0.0/24",
            routeClass = LanRouteClass.ON_LINK,
            viaHopIp = "192.168.0.1",
            hopIndex = 1,
        )
        val g8 = LanTargetGroup(
            id = "g8",
            label = "192.168.8.0/24",
            hosts = (10..13).map { parseIpv4("192.168.8.$it")!! },
            subnetCidr = "192.168.8.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
            viaHopIp = "192.168.8.1",
            hopIndex = 2,
        )
        val g50 = LanTargetGroup(
            id = "g50",
            label = "192.168.50.0/24",
            hosts = (10..15).map { parseIpv4("192.168.50.$it")!! },
            subnetCidr = "192.168.50.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
            viaHopIp = "192.168.50.1",
            hopIndex = 3,
        )
        val groups = listOf(gLocal, g8, g50)
        val hosts = groups.flatMap { group ->
            group.hosts.map { ipInt ->
                LanHostResult(
                    ip = formatIpv4(ipInt),
                    subnetGroupId = group.id,
                    subnetLabel = group.label,
                )
            }
        }
        val routeHops = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ON_LINK),
            LanRouteHop(2, "192.168.8.1", parseIpv4("192.168.8.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
            LanRouteHop(3, "192.168.50.1", parseIpv4("192.168.50.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
        )
        val result = LanScanResult(
            id = "radial-route",
            subnetCidr = "192.168.0.0/24, 192.168.8.0/24, 192.168.50.0/24",
            phoneIp = "192.168.0.138",
            gatewayIp = "192.168.0.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = hosts.size,
            totalProbes = hosts.size,
            completedProbes = hosts.size,
            hosts = hosts,
            targetGroups = groups,
            routeHops = routeHops,
        )

        val layout = buildLanTopologyLayout(result)
        val hop1 = layout.nodes.first { it.id == "hop-1" }
        val hop2 = layout.nodes.first { it.id == "hop-2" }
        val hop3 = layout.nodes.first { it.id == "hop-3" }
        assertEquals(1, layout.nodes.count { it.isGateway })
        assertTrue(hop1.isGateway)
        val phone = layout.nodes.first { it.isPhone }
        // Bottom-up topology: phone at the bottom, hops climbing upward.
        assertTrue(phone.y > hop1.y)
        assertTrue(hop1.y > hop2.y)
        assertTrue(hop2.y > hop3.y)
        assertEquals("hop-1", layout.nodes.first { it.isGateway }.id)
        assertTrue(layout.edges.any { it.fromId == "phone" && it.toId == "hop-1" })
        assertTrue(layout.edges.any { it.fromId == "hop-1" && it.toId == "hop-2" })
        assertTrue(layout.edges.any { it.fromId == "hop-2" && it.toId == "hop-3" })

        // Local ON_LINK hosts orbit gateway #1 rather than a duplicate gateway.
        val localHost = layout.nodes.first { it.hostIp == "192.168.0.10" }
        assertEquals("hop-1", localHost.parentNodeId)
        assertEquals(1, localHost.parentHopIndex)
        assertTrue(layout.edges.any {
            it.fromId == "hop-1" && it.toId == localHost.id && it.kind == LanTopologyEdgeKind.LOCAL
        })

        val hostNodes = layout.nodes.filter { it.isHostNode }
        assertEquals(12, hostNodes.size)
        hostNodes.forEach { host ->
            val owner = layout.nodes.first { it.id == host.parentNodeId }
            val distance = hypot(host.x - owner.x, host.y - owner.y)
            assertTrue(distance <= owner.ringRadius + 0.0001f)
            assertTrue(distance > 0f)
            assertTrue(host.parentHopIndex != null)
        }

        // Adjacent route hops are separated by both ring radii plus a gap.
        val adjacent = listOf(hop1 to hop2, hop2 to hop3)
        adjacent.forEach { (first, second) ->
            val distance = hypot(first.x - second.x, first.y - second.y)
            assertTrue(distance > first.ringRadius + second.ringRadius)
        }
        assertTrue(hop1.ringRadius > 0f)
        assertTrue(hop2.ringRadius > 0f)
        assertTrue(hop3.ringRadius > 0f)

        assertEquals("192.168.50.0/24", hop3.networkLabel)
        assertEquals("192.168.8.0/24", hop2.networkLabel)
        assertTrue(layout.groupLabels.isEmpty())
        assertTrue(layout.nodes.all { it.x in 0f..1f && it.y in 0f..1f })
    }

    @Test
    fun `100 hosts use multi-ring radial layout without overlap`() {
        val hostInts = (2..101).map { parseIpv4("192.168.0.$it")!! }
        val g0 = LanTargetGroup(
            id = "g0",
            label = "192.168.0.0/24",
            hosts = hostInts,
            subnetCidr = "192.168.0.0/24",
            routeClass = LanRouteClass.ON_LINK,
            viaHopIp = "192.168.0.1",
            hopIndex = 1,
        )
        val hosts = hostInts.map { ipInt ->
            LanHostResult(
                ip = formatIpv4(ipInt),
                subnetGroupId = g0.id,
                subnetLabel = g0.label,
            )
        }
        val result = LanScanResult(
            id = "radial-100",
            subnetCidr = "192.168.0.0/24",
            phoneIp = "192.168.0.138",
            gatewayIp = "192.168.0.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = hosts.size,
            totalProbes = hosts.size,
            completedProbes = hosts.size,
            hosts = hosts,
            targetGroups = listOf(g0),
            routeHops = listOf(
                LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ON_LINK),
            ),
        )

        val layout = buildLanTopologyLayout(result)
        val hop = layout.nodes.first { it.id == "hop-1" }
        val hostNodes = layout.nodes.filter { it.isHostNode }
        assertEquals(100, hostNodes.size)
        assertTrue(hostNodes.all { it.parentNodeId == "hop-1" && it.parentHopIndex == 1 })

        val distinctRings = hostNodes
            .map { host -> hypot(host.x - hop.x, host.y - hop.y).times(10_000f).roundToInt() }
            .distinct()
        assertTrue("expected multi-ring layout, got $distinctRings", distinctRings.size >= 4)
        assertTrue(hostNodes.all { host ->
            hypot(host.x - hop.x, host.y - hop.y) <= hop.ringRadius + 0.0001f
        })
        assertTrue(layout.nodes.all { it.x in 0f..1f && it.y in 0f..1f })

        var minimumDistance = Float.MAX_VALUE
        for (firstIndex in hostNodes.indices) {
            for (secondIndex in firstIndex + 1 until hostNodes.size) {
                val first = hostNodes[firstIndex]
                val second = hostNodes[secondIndex]
                minimumDistance = minOf(
                    minimumDistance,
                    hypot(first.x - second.x, first.y - second.y),
                )
            }
        }
        assertTrue("host nodes overlap (min=$minimumDistance)", minimumDistance > 0.02f)
    }

    @Test
    fun `focus branch metadata follows hop index for repeated hop ips`() {
        val gLocal = LanTargetGroup(
            id = "g0",
            label = "192.168.0.0/24",
            hosts = listOf(parseIpv4("192.168.0.10")!!),
            subnetCidr = "192.168.0.0/24",
            routeClass = LanRouteClass.ON_LINK,
            viaHopIp = "192.168.0.1",
            hopIndex = 1,
        )
        val gDup = LanTargetGroup(
            id = "gdup",
            label = "192.168.99.0/24",
            hosts = listOf(parseIpv4("192.168.99.10")!!),
            subnetCidr = "192.168.99.0/24",
            routeClass = LanRouteClass.ROUTED_PRIVATE,
            viaHopIp = "192.168.0.1",
            hopIndex = 3,
        )
        val result = LanScanResult(
            id = "focus-repeated-hop",
            subnetCidr = "192.168.0.0/24, 192.168.99.0/24",
            phoneIp = "192.168.0.138",
            gatewayIp = "192.168.0.1",
            startedAtMs = 1L,
            finishedAtMs = 2L,
            totalHosts = 2,
            totalProbes = 2,
            completedProbes = 2,
            hosts = listOf(
                LanHostResult("192.168.0.10", subnetGroupId = "g0", subnetLabel = gLocal.label),
                LanHostResult("192.168.99.10", subnetGroupId = "gdup", subnetLabel = gDup.label),
            ),
            targetGroups = listOf(gLocal, gDup),
            routeHops = listOf(
                LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ON_LINK),
                LanRouteHop(2, "10.0.0.1", parseIpv4("10.0.0.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
                LanRouteHop(3, "192.168.0.1", parseIpv4("192.168.0.1")!!, listOf(1L), LanRouteClass.ROUTED_PRIVATE),
            ),
        )
        val layout = buildLanTopologyLayout(result)
        val hop3 = layout.nodes.first { it.id == "hop-3" }
        val host3 = layout.nodes.first { it.hostIp == "192.168.99.10" }
        val host1 = layout.nodes.first { it.hostIp == "192.168.0.10" }

        assertEquals("hop-3", host3.parentNodeId)
        assertEquals(3, host3.parentHopIndex)
        assertEquals(setOf("hop-3", host3.id), lanTopologyBranchNodeIds(layout, "hop-3"))
        assertEquals(setOf("hop-1", host1.id), lanTopologyBranchNodeIds(layout, "hop-1"))
        assertNotNull(lanTopologyFocusBounds(layout, "hop-3"))

        // Focus-mode hit testing must still resolve host taps under the hop.
        assertEquals(
            host3.id,
            findLanTopologyNode(layout, host3.x, host3.y, 0.08f, focusedNodeId = "hop-3")?.id,
        )
        assertEquals(
            "hop-3",
            findLanTopologyNode(layout, hop3.x, hop3.y, 0.08f, focusedNodeId = "hop-3")?.id,
        )
        assertNull(findLanTopologyNode(layout, host1.x, host1.y, 0.08f, focusedNodeId = "hop-3"))
    }

    @Test
    fun `host port scan plan validates ranges and enforces the host port cap`() {
        val quick = buildLanHostPortScanPlan(
            hostIp = "192.168.1.10",
            profile = LanScanProfile.QUICK,
            customPortsInput = "",
            timeoutMs = 400,
        )
        assertNotNull(quick.plan)
        assertEquals(LAN_QUICK_PORTS.distinct().sorted(), quick.plan!!.ports)
        assertEquals(quick.plan!!.ports.size, quick.plan!!.totalProbes)

        val custom = buildLanHostPortScanPlan(
            hostIp = "192.168.1.10",
            profile = LanScanProfile.CUSTOM,
            customPortsInput = "22, 80-82",
            timeoutMs = 400,
        )
        assertEquals(listOf(22, 80, 81, 82), custom.plan!!.ports)

        assertTrue(
            buildLanHostPortScanPlan(
                hostIp = "not-an-ip",
                profile = LanScanProfile.QUICK,
                customPortsInput = "",
            ).error.isNotBlank(),
        )
        val overCap = buildLanHostPortScanPlan(
            hostIp = "192.168.1.10",
            profile = LanScanProfile.CUSTOM,
            customPortsInput = "1-65536",
        )
        assertTrue(overCap.error.isNotBlank())
        val fullRange = buildLanHostPortScanPlan(
            hostIp = "192.168.1.10",
            profile = LanScanProfile.CUSTOM,
            customPortsInput = "1-65535",
        )
        assertNotNull(fullRange.plan)
        assertEquals(LAN_HOST_PORT_SCAN_MAX_PORTS, fullRange.plan!!.ports.size)
        assertEquals(LanScanMode.ROUTE_DISCOVERY, LanScanUiState().scanMode)
    }

    @Test
    fun `host port scan merge unions ports and reclassifies the host role`() {
        val hosts = listOf(
            LanHostResult(
                ip = "192.168.1.10",
                role = LanHostRole.UNKNOWN,
                openPorts = listOf(80),
            ),
            LanHostResult(
                ip = "192.168.1.11",
                role = LanHostRole.SERVER,
                openPorts = listOf(22),
            ),
        )
        val merged = mergeLanHostPortScanResults(
            hosts = hosts,
            hostIp = "192.168.1.10",
            foundPorts = listOf(554, 80),
        )
        val updated = merged.first { it.ip == "192.168.1.10" }
        assertEquals(listOf(80, 554), updated.openPorts)
        assertEquals(LanHostRole.CAMERA, updated.role)
        val other = merged.first { it.ip == "192.168.1.11" }
        assertEquals(listOf(22), other.openPorts)
        assertEquals(LanHostRole.SERVER, other.role)
    }

    @Test
    fun `host ping merge updates only the target host latency`() {
        val hosts = listOf(
            LanHostResult("192.168.1.10", latencyMs = 14L),
            LanHostResult("192.168.1.11", latencyMs = 25L),
        )
        val updated = mergeLanHostPingLatency(
            hosts = hosts,
            hostIp = "192.168.1.10",
            latencyMs = 7L,
        )
        assertEquals(7L, updated.first { it.ip == "192.168.1.10" }.latencyMs)
        assertEquals(25L, updated.first { it.ip == "192.168.1.11" }.latencyMs)
    }

    @Test
    fun `consecutive duplicate route hops collapse while non-consecutive repeats remain`() {
        val repeated = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!),
            LanRouteHop(2, "192.168.0.1", parseIpv4("192.168.0.1")!!),
            LanRouteHop(3, "192.168.0.1", parseIpv4("192.168.0.1")!!),
        )
        assertEquals(
            listOf(1),
            collapseConsecutiveDuplicateRouteHops(repeated).map { it.hopNumber },
        )

        val bridgedWisp = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!),
            LanRouteHop(2, "10.0.0.1", parseIpv4("10.0.0.1")!!),
            LanRouteHop(3, "192.168.0.1", parseIpv4("192.168.0.1")!!),
            LanRouteHop(4, "192.168.12.1", parseIpv4("192.168.12.1")!!),
        )
        assertEquals(
            listOf(1, 2, 3, 4),
            collapseConsecutiveDuplicateRouteHops(bridgedWisp).map { it.hopNumber },
        )

        val withGap = listOf(
            LanRouteHop(1, "192.168.0.1", parseIpv4("192.168.0.1")!!),
            LanRouteHop(2),
            LanRouteHop(3, "192.168.0.1", parseIpv4("192.168.0.1")!!),
        )
        assertEquals(
            listOf(1, 2),
            collapseConsecutiveDuplicateRouteHops(withGap).map { it.hopNumber },
        )
    }

}
