package com.swp81x.nrsuite.core.lanscan

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanScanHistoryStoreTest {
    private val directory = File(System.getProperty("java.io.tmpdir"), "nrsuite-lanscan-test-${System.nanoTime()}")
    private val file = File(directory, "history.json")

    @After
    fun cleanup() {
        directory.deleteRecursively()
    }

    private fun result(id: String, hostCount: Int = 1): LanScanResult = LanScanResult(
        id = id,
        subnetCidr = "192.168.1.0/24",
        phoneIp = "192.168.1.50",
        gatewayIp = "192.168.1.1",
        startedAtMs = 100L,
        finishedAtMs = 200L,
        totalHosts = 254,
        totalProbes = 20,
        completedProbes = 20,
        hosts = (1..hostCount).map { index ->
            LanHostResult(
                ip = "192.168.1.${index + 10}",
                role = LanHostRole.SERVER,
                openPorts = listOf(80),
                latencyMs = 4L,
            )
        },
    )

    @Test
    fun `saves and restores scan history newest first`() {
        val store = LanScanHistoryStore(file, maxEntries = 2)
        store.save(result("a"))
        store.save(result("b"))
        val saved = store.save(result("c"))
        assertEquals(listOf("c", "b"), saved.map { it.id })

        val loaded = store.load()
        assertEquals(listOf("c", "b"), loaded.map { it.id })
        assertEquals("192.168.1.11", loaded.first().hosts.first().ip)
        assertEquals(listOf(80), loaded.first().hosts.first().openPorts)
        assertEquals(4L, loaded.first().hosts.first().latencyMs)
    }

    @Test
    fun `corrupt history file is ignored safely`() {
        directory.mkdirs()
        file.writeText("{not-json")
        val store = LanScanHistoryStore(file)
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `deduplicates same scan id on save`() {
        val store = LanScanHistoryStore(file)
        store.save(result("same", hostCount = 1))
        store.save(result("same", hostCount = 2))
        val loaded = store.load()
        assertEquals(1, loaded.size)
        assertEquals(2, loaded.first().hostCount)
    }
    @Test
    fun `clears persisted history`() {
        val store = LanScanHistoryStore(file)
        store.save(result("a"))
        store.clear()
        assertTrue(store.load().isEmpty())
    }

}
