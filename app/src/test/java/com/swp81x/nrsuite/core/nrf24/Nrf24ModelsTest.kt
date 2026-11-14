package com.swp81x.nrsuite.core.nrf24

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Test

class Nrf24ModelsTest {
    @Test
    fun addressNormalizationDropsSeparatorsAndUppercases() {
        assertEquals("E7E7E7E7EE", normalizeNrf24Address("e7:e7-e7 e7:ee"))
        assertEquals("0123456789", normalizeNrf24Address("01:23:45:67:89"))
    }

    @Test
    fun addressValidationRequiresExactlyFiveBytes() {
        assertTrue(isValidNrf24Address("E7E7E7E7E7"))
        assertTrue(isValidNrf24Address("e7-e7-e7-e7-e7"))
        assertFalse(isValidNrf24Address("E7E7E7E7"))
        assertFalse(isValidNrf24Address("E7E7E7E7E7E7"))
        assertFalse(isValidNrf24Address("G7E7E7E7E7"))
    }

    @Test
    fun nrf24CardIsHiddenForConnectedFirmwareWithoutFeature() {
        assertTrue(shouldShowNrf24Card(isDeviceConnected = false, features = emptySet()))
        assertTrue(shouldShowNrf24Card(isDeviceConnected = true, features = setOf("nrf24")))
        assertFalse(shouldShowNrf24Card(isDeviceConnected = true, features = setOf("wifi")))
        assertFalse(shouldShowNrf24Card(isDeviceConnected = true, features = emptySet()))
    }

    @Test
    fun payloadAndChannelAreClampedToFirmwareLimits() {
        assertEquals(1, sanitizeNrf24PayloadSize(0))
        assertEquals(32, sanitizeNrf24PayloadSize(99))
        assertEquals(0, sanitizeNrf24Channel(-1))
        assertEquals(125, sanitizeNrf24Channel(126))
    }

    @Test
    fun packetEventParsingIsBoundedTo32BytesAndPreservesCounter() {
        val event = JSONObject()
            .put("data", "AA".repeat(40))
            .put("channel", 77)
            .put("pipe", 2)
            .put("len", 40)
            .put("counter", 1234)
            .put("rpd", true)
            .put("timestamp_ms", 88)
        val packet = parseNrf24Packet(event, receivedAtMs = 99L)
        assertEquals(1234L, packet.counter)
        assertEquals(77, packet.channel)
        assertEquals(2, packet.pipe)
        assertEquals(32, packet.length)
        assertEquals(64, packet.dataHex.length)
        assertTrue(packet.rpd)
        assertEquals(88L, packet.firmwareTimestampMs)
        assertEquals(99L, packet.receivedAtMs)
    }

    @Test
    fun scanEventCombinesRpdAndCarrierArrays() {
        val event = JSONObject()
            .put("channels_scanned", 126)
            .put("active_channels", 2)
            .put(
                "rpd_hits",
                org.json.JSONArray(listOf(0, 0, 4, 0)),
            )
            .put(
                "carrier_hits",
                org.json.JSONArray(listOf(0, 1, 2, 0)),
            )
            .put(
                "top_channels",
                org.json.JSONArray().put(
                    JSONObject()
                        .put("channel", 2)
                        .put("rpd_hits", 4)
                        .put("carrier_hits", 2)
                        .put("score", 10),
                ),
            )
        val result = parseNrf24ScanResult(event, receivedAtMs = 55L)
        assertEquals(4, result.channels.size)
        assertEquals(10, result.channels[2].score)
        assertEquals(1, result.topChannels.size)
        assertEquals(10, result.topChannels.first().score)
        assertEquals(55L, result.receivedAtMs)
    }

    @Test
    fun packetAndMonitorBuffersStayBounded() {
        val packet = Nrf24Packet(
            counter = 1L,
            channel = 76,
            pipe = 0,
            length = 1,
            dataHex = "AA",
            rpd = false,
            receivedAtMs = 1L,
        )
        var packets = emptyList<Nrf24Packet>()
        repeat(150) { index ->
            packets = prependBoundedNrf24Packet(
                packets,
                packet.copy(counter = index.toLong()),
                limit = 100,
            )
        }
        assertEquals(100, packets.size)
        assertEquals(149L, packets.first().counter)

        val bucket = Nrf24MonitorBucket(
            channel = 76,
            bucket = 0L,
            bucketMs = 500,
            elapsedMs = 500,
            samples = 100,
            rpdHits = 2,
            carrierHits = 1,
            rpdPercent = 2.0,
            receivedAtMs = 1L,
        )
        var buckets = emptyList<Nrf24MonitorBucket>()
        repeat(300) { index ->
            buckets = appendBoundedNrf24MonitorBucket(
                buckets,
                bucket.copy(bucket = index.toLong()),
                limit = 240,
            )
        }
        assertEquals(240, buckets.size)
        assertEquals(299L, buckets.last().bucket)
    }
}
