package com.swp81x.nrsuite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcapManagerFilterTest {
    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)

    private fun entry(
        id: String,
        name: String,
        ssid: String = "",
        bssid: String = "",
        sha256: String? = shaA,
        external: Boolean = false,
        readable: Boolean = true,
        cracked: Boolean = false,
        used: Int = 0,
        protected: Int = 0,
        duplicateOfId: String? = null,
        handshakes: Int = 1,
    ) = PcapManagerEntry(
        id = id,
        displayName = name,
        storageKey = id,
        uriString = "content://test/$id",
        localPath = if (external) null else id,
        isExternal = external,
        sizeBytes = 1024L,
        modifiedAt = 1_700_000_000_000L,
        sha256 = sha256,
        readable = readable,
        handshakeCount = handshakes,
        ssids = listOfNotNull(ssid.takeIf { it.isNotBlank() }),
        bssids = listOfNotNull(bssid.takeIf { it.isNotBlank() }),
        cracked = cracked,
        usedByCount = used,
        protectedByCount = protected,
        duplicateOfId = duplicateOfId,
    )

    private val entries = listOf(
        entry(
            id = "local-home",
            name = "HomeCapture.pcap",
            ssid = "HomeNet",
            bssid = "AA:BB:CC:DD:EE:FF",
            sha256 = shaA,
            cracked = true,
            handshakes = 3,
        ),
        entry(
            id = "external-lab",
            name = "lab-session.pcap",
            ssid = "Lab WiFi",
            bssid = "11:22:33:44:55:66",
            sha256 = shaB,
            external = true,
            readable = false,
            used = 1,
            protected = 1,
        ),
        entry(
            id = "local-duplicate",
            name = "HomeCapture-copy.pcap",
            ssid = "HomeNet",
            bssid = "AA:BB:CC:DD:EE:FF",
            sha256 = shaA,
            duplicateOfId = "local-home",
            used = 1,
        ),
    )

    @Test
    fun searchMatchesFilenameSsidBssidAndSha256CaseInsensitively() {
        fun result(query: String) = filterPcapManagerEntries(
            entries = entries,
            query = query,
            sourceFilter = PcapManagerSourceFilter.ALL,
            statusFilter = PcapManagerStatusFilter.ALL,
        ).map { it.id }

        assertEquals(listOf("local-home", "local-duplicate"), result("homecapture"))
        assertEquals(listOf("local-home", "local-duplicate"), result("homenet"))
        assertEquals(listOf("local-home", "local-duplicate"), result("aa:bb:cc"))
        assertEquals(listOf("local-home", "local-duplicate"), result("aabbccddeeff"))
        assertEquals(listOf("external-lab"), result(shaB.uppercase()))
    }

    @Test
    fun searchMatchesStatusAndSourceFields() {
        assertEquals(
            listOf("local-home"),
            filterPcapManagerEntries(
                entries,
                query = "cracked app-local",
                sourceFilter = PcapManagerSourceFilter.ALL,
                statusFilter = PcapManagerStatusFilter.ALL,
            ).map { it.id },
        )
        assertEquals(
            listOf("local-duplicate"),
            filterPcapManagerEntries(
                entries,
                query = "duplicate used",
                sourceFilter = PcapManagerSourceFilter.ALL,
                statusFilter = PcapManagerStatusFilter.ALL,
            ).map { it.id },
        )
        assertEquals(
            listOf("external-lab"),
            filterPcapManagerEntries(
                entries,
                query = "protected external unreadable",
                sourceFilter = PcapManagerSourceFilter.ALL,
                statusFilter = PcapManagerStatusFilter.ALL,
            ).map { it.id },
        )
    }

    @Test
    fun sourceAndStatusFiltersCombineWithSearch() {
        val external = filterPcapManagerEntries(
            entries,
            query = "",
            sourceFilter = PcapManagerSourceFilter.EXTERNAL,
            statusFilter = PcapManagerStatusFilter.ALL,
        )
        assertEquals(listOf("external-lab"), external.map { it.id })

        val protected = filterPcapManagerEntries(
            entries,
            query = "",
            sourceFilter = PcapManagerSourceFilter.ALL,
            statusFilter = PcapManagerStatusFilter.PROTECTED,
        )
        assertEquals(listOf("external-lab"), protected.map { it.id })

        val crackedHome = filterPcapManagerEntries(
            entries,
            query = "home",
            sourceFilter = PcapManagerSourceFilter.APP_LOCAL,
            statusFilter = PcapManagerStatusFilter.CRACKED,
        )
        assertEquals(listOf("local-home"), crackedHome.map { it.id })
    }

    @Test
    fun unreadableAndDuplicateFiltersWork() {
        val unreadable = filterPcapManagerEntries(
            entries,
            query = "",
            sourceFilter = PcapManagerSourceFilter.ALL,
            statusFilter = PcapManagerStatusFilter.UNREADABLE,
        )
        assertEquals(listOf("external-lab"), unreadable.map { it.id })

        val duplicates = filterPcapManagerEntries(
            entries,
            query = "",
            sourceFilter = PcapManagerSourceFilter.ALL,
            statusFilter = PcapManagerStatusFilter.DUPLICATE,
        )
        assertEquals(listOf("local-duplicate"), duplicates.map { it.id })
    }

    @Test
    fun noMatchReturnsEmptyListWithoutMutatingInventory() {
        val filtered = filterPcapManagerEntries(
            entries,
            query = "does-not-exist",
            sourceFilter = PcapManagerSourceFilter.ALL,
            statusFilter = PcapManagerStatusFilter.ALL,
        )

        assertTrue(filtered.isEmpty())
        assertEquals(3, entries.size)
    }

    @Test
    fun handshakeTargetsGroupBySsidAndBssid() {
        val targets = groupPcapHandshakeTargets(
            listOf(
                "HomeNet" to "aa:bb:cc:dd:ee:ff",
                "HomeNet" to "AA:BB:CC:DD:EE:FF",
                null to "11:22:33:44:55:66",
                "Lab" to "11:22:33:44:55:66",
                "Ignored" to " ",
            ),
        )

        assertEquals(3, targets.size)
        assertEquals(PcapHandshakeTarget("HomeNet", "AA:BB:CC:DD:EE:FF", 2), targets[0])
        assertEquals(PcapHandshakeTarget("Lab", "11:22:33:44:55:66", 1), targets[1])
        assertEquals(PcapHandshakeTarget("", "11:22:33:44:55:66", 1), targets[2])
    }

    @Test
    fun deleteFeedbackReportsSuccessAndPartialFailureCounts() {
        assertEquals("1 PCAP deleted", formatPcapManagerDeleteMessage(1, 0, 0))
        assertEquals("3 PCAPs deleted", formatPcapManagerDeleteMessage(3, 0, 0))
        assertEquals(
            "2 PCAPs deleted · 1 protected file kept",
            formatPcapManagerDeleteMessage(2, 1, 0),
        )
        assertEquals(
            "2 PCAPs deleted · 1 deletion failed",
            formatPcapManagerDeleteMessage(2, 0, 1),
        )
        assertEquals(
            "1 PCAP deleted · 2 protected files kept · 1 deletion failed",
            formatPcapManagerDeleteMessage(1, 2, 1),
        )
        assertEquals("No PCAP files deleted", formatPcapManagerDeleteMessage(0, 0, 0))
    }
}
