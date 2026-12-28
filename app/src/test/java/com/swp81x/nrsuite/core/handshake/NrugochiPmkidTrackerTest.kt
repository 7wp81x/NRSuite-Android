package com.swp81x.nrsuite.core.handshake

import com.swp81x.nrsuite.core.wpa.PmkidVerifier
import com.swp81x.nrsuite.core.wpa.WpaHandshakeVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NrugochiPmkidTrackerTest {

    @Test
    fun `valid beacon plus M1 produces a vulnerable target with minimal frames`() {
        val bytes = pmkidBytes(SSID, PASSWORD)
        val tracker = NrugochiPmkidTracker(listOf(BSSID_TEXT to SSID))

        tracker.onFrame(buildBeaconFrame(BSSID, SSID))
        val updates = tracker.onFrame(buildM1Frame(bytes, BSSID, STATION))

        assertEquals(1, updates.size)
        assertEquals(AutoHandshakePmkidStatus.VULNERABLE, updates.single().status)
        assertEquals(AutoHandshakePmkidStatus.VULNERABLE, tracker.status(BSSID_KEY))
        assertNotNull(tracker.pmkid(BSSID_KEY))
        assertTrue(tracker.m1Seen(BSSID_KEY))
        assertEquals(2, tracker.minimalFrames(BSSID_KEY).size)
        assertTrue(tracker.allDefinitive())
    }

    @Test
    fun `late beacon still pairs with an earlier M1`() {
        val bytes = pmkidBytes(SSID, PASSWORD)
        val tracker = NrugochiPmkidTracker(listOf(BSSID_TEXT to SSID))

        val first = tracker.onFrame(buildM1Frame(bytes, BSSID, STATION))
        assertEquals(AutoHandshakePmkidStatus.VULNERABLE, first.single().status)
        assertTrue(tracker.minimalFrames(BSSID_KEY).size == 1)

        tracker.onFrame(buildBeaconFrame(BSSID, SSID))
        assertEquals(2, tracker.minimalFrames(BSSID_KEY).size)
    }

    @Test
    fun `all-zero PMKID is retained but classified as not vulnerable`() {
        val tracker = NrugochiPmkidTracker(listOf(BSSID_TEXT to SSID))
        val update = tracker.onFrame(buildM1Frame(ByteArray(16), BSSID, STATION)).single()

        assertEquals(AutoHandshakePmkidStatus.NOT_VULNERABLE, update.status)
        assertTrue(update.pmkid!!.isAllZero)
        assertFalse(update.pmkid!!.isValid)
        assertTrue(tracker.allDefinitive())
    }

    @Test
    fun `M1 without PMKID is definitive not vulnerable`() {
        val tracker = NrugochiPmkidTracker(listOf(BSSID_TEXT to SSID))
        val update = tracker.onFrame(buildM1Frame(pmkid = null, BSSID, STATION)).single()

        assertEquals(AutoHandshakePmkidStatus.NOT_VULNERABLE, update.status)
        assertNull(update.pmkid)
        assertTrue(update.m1Observed)
        assertTrue(tracker.m1Seen(BSSID_KEY))
        assertTrue(tracker.allDefinitive())
    }

    @Test
    fun `multi-AP tracker only updates the BSSID owning the frame`() {
        val otherBssid = byteArrayOf(0x30, 1, 2, 3, 4, 5)
        val otherText = "30:01:02:03:04:05"
        val otherKey = "300102030405"
        val tracker = NrugochiPmkidTracker(
            listOf(BSSID_TEXT to SSID, otherText to "OtherNet"),
        )

        tracker.onFrame(buildM1Frame(ByteArray(16), otherBssid, STATION))

        assertEquals(AutoHandshakePmkidStatus.NOT_ATTEMPTED, tracker.status(BSSID_KEY))
        assertEquals(AutoHandshakePmkidStatus.NOT_VULNERABLE, tracker.status(otherKey))
        assertFalse(tracker.allDefinitive())
    }

    private fun pmkidBytes(ssid: String, password: String): ByteArray {
        val pmk = WpaHandshakeVerifier.derivePmk(password, ssid)
        return PmkidVerifier.computePmkid(pmk, BSSID, STATION)
    }

    private fun buildM1Frame(
        pmkid: ByteArray?,
        bssid: ByteArray,
        station: ByteArray,
    ): ByteArray {
        val keyData = mutableListOf<Byte>()
        keyData.addAll(
            listOf(
                0x30, 0x14, 0x01, 0x00, 0x00, 0x0F, 0xAC, 0x04,
                0x01, 0x00, 0x00, 0x0F, 0xAC, 0x04,
                0x01, 0x00, 0x00, 0x0F, 0xAC, 0x02, 0x00, 0x00,
            ).map { it.toByte() },
        )
        if (pmkid != null) {
            keyData.addAll(listOf(0xDD, 0x14, 0x00, 0x0F, 0xAC, 0x04).map { it.toByte() })
            keyData.addAll(pmkid.toList())
        }

        val eapolBody = MutableList<Byte>(95 + keyData.size) { 0 }
        eapolBody[0] = 2
        eapolBody[2] = 0x8A.toByte()
        eapolBody[5] = 1
        for (i in 0 until 32) eapolBody[13 + i] = 0x55
        eapolBody[93] = (keyData.size shr 8).toByte()
        eapolBody[94] = (keyData.size and 0xFF).toByte()
        for (i in keyData.indices) eapolBody[95 + i] = keyData[i]

        val eapol = mutableListOf<Byte>()
        eapol.add(0x02)
        eapol.add(0x03)
        eapol.add(((eapolBody.size shr 8) and 0xFF).toByte())
        eapol.add((eapolBody.size and 0xFF).toByte())
        eapol.addAll(eapolBody)

        val frame = mutableListOf<Byte>()
        frame.addAll(ByteArray(13).toList())
        frame[2] = 13
        frame.addAll(listOf(0x08, 0x02).map { it.toByte() })
        frame.addAll(ByteArray(2).toList())
        frame.addAll(station.toList())
        frame.addAll(bssid.toList())
        frame.addAll(bssid.toList())
        frame.addAll(ByteArray(2).toList())
        frame.addAll(listOf(0xAA, 0xAA, 0x03, 0x00, 0x00, 0x00, 0x88, 0x8E).map { it.toByte() })
        frame.addAll(eapol)
        return frame.toByteArray()
    }

    private fun buildBeaconFrame(bssid: ByteArray, ssid: String): ByteArray {
        val frame = mutableListOf<Byte>()
        frame.addAll(ByteArray(13).toList())
        frame[2] = 13
        frame.addAll(listOf(0x80, 0x00).map { it.toByte() })
        frame.addAll(ByteArray(2).toList())
        frame.addAll(ByteArray(6) { 0xFF.toByte() }.toList())
        frame.addAll(bssid.toList())
        frame.addAll(bssid.toList())
        frame.addAll(ByteArray(2).toList())
        frame.addAll(ByteArray(12).toList())
        val ssidBytes = ssid.toByteArray()
        frame.add(0x00)
        frame.add(ssidBytes.size.toByte())
        frame.addAll(ssidBytes.toList())
        return frame.toByteArray()
    }

    private companion object {
        const val SSID = "LabNetwork"
        const val PASSWORD = "password123"
        const val BSSID_TEXT = "10:01:02:03:04:05"
        const val BSSID_KEY = "100102030405"
        val BSSID = byteArrayOf(0x10, 1, 2, 3, 4, 5)
        val STATION = byteArrayOf(0x20, 1, 2, 3, 4, 5)
    }
}
