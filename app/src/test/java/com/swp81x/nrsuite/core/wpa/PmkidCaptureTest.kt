package com.swp81x.nrsuite.core.wpa

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PmkidCaptureTest {

    @Test
    fun `parses PMKID KDE from an M1 key data frame`() {
        val pmkid = ByteArray(16) { (0xA0 + it).toByte() }
        val frame = buildM1Frame(pmkid = pmkid)

        val parsed = PmkidParser.parse(frame)

        assertNotNull(parsed)
        assertEquals(pmkid.toHexLower(), parsed!!.pmkidHex)
        assertEquals("10:01:02:03:04:05", parsed.bssid)
        assertEquals("20:01:02:03:04:05", parsed.station)
        assertEquals(2, parsed.keyDescriptorVersion)
        assertTrue(parsed.isValid)
        assertFalse(parsed.isAllZero)
    }

    @Test
    fun `retains an all-zero PMKID for capture testing but marks it invalid`() {
        val frame = buildM1Frame(pmkid = ByteArray(16))

        val parsed = PmkidParser.parse(frame)

        assertNotNull(parsed)
        assertTrue(parsed!!.isAllZero)
        assertFalse(parsed.isValid)
    }

    @Test
    fun `parses PMKID from an RSN IE PMKID list`() {
        val pmkid = ByteArray(16) { (0x30 + it).toByte() }
        val frame = buildM1Frame(pmkid = pmkid, useKde = false)

        val parsed = PmkidParser.parse(frame)

        assertNotNull(parsed)
        assertEquals(pmkid.toHexLower(), parsed!!.pmkidHex)
    }

    @Test
    fun `ignores M1 frames without a PMKID KDE`() {
        val frame = buildM1Frame(pmkid = null)

        assertNull(PmkidParser.parse(frame))
        assertTrue(PmkidParser.isM1(frame))
    }

    @Test
    fun `inspectM1 reports BSSID even without a PMKID`() {
        val inspection = PmkidParser.inspectM1(buildM1Frame(pmkid = null))

        assertNotNull(inspection)
        assertEquals("10:01:02:03:04:05", inspection!!.bssid)
        assertEquals("20:01:02:03:04:05", inspection.station)
        assertFalse(inspection.hasPmkid)
    }

    @Test
    fun `reports M1 detection separately from PMKID extraction`() {
        val beacon = buildBeaconFrame(byteArrayOf(0x10, 1, 2, 3, 4, 5), "LabNetwork")
        val m1WithPmkid = buildM1Frame(pmkid = ByteArray(16) { 7 })

        assertFalse(PmkidParser.isM1(beacon))
        assertTrue(PmkidParser.isM1(m1WithPmkid))
    }

    @Test
    fun `collector pairs a beacon SSID with the M1 PMKID`() {
        val bssid = byteArrayOf(0x10, 1, 2, 3, 4, 5)
        val station = byteArrayOf(0x20, 1, 2, 3, 4, 5)
        val collector = PmkidCaptureCollector()
        val beacon = buildBeaconFrame(bssid, "LabNetwork")

        assertNull(collector.onFrame(beacon))
        val pmkid = collector.onFrame(buildM1Frame(ByteArray(16) { 7 }, bssid, station))

        assertNotNull(pmkid)
        assertEquals("LabNetwork", pmkid!!.ssid)
        assertEquals(2, collector.minimalFrames().size)
        assertNull(collector.onFrame(buildM1Frame(ByteArray(16) { 7 }, bssid, station)))
    }

    @Test
    fun `verifies a passphrase against a computed PMKID`() {
        val bssid = byteArrayOf(0x10, 1, 2, 3, 4, 5)
        val station = byteArrayOf(0x20, 1, 2, 3, 4, 5)
        val ssid = "LabNetwork"
        val passphrase = "correct horse battery staple"
        val pmk = WpaHandshakeVerifier.derivePmk(passphrase, ssid)
        val pmkidBytes = PmkidVerifier.computePmkid(pmk, bssid, station)
        val captured = CapturedPmkid(
            pmkidHex = pmkidBytes.toHexLower(),
            bssid = bssid.toMacString(),
            station = station.toMacString(),
            ssid = ssid,
        )

        assertTrue(PmkidVerifier.verify(captured, ssid, passphrase))
        assertFalse(PmkidVerifier.verify(captured, ssid, "wrong password"))
    }

    @Test
    fun `all-zero PMKID never verifies`() {
        val captured = CapturedPmkid(
            pmkidHex = "0".repeat(32),
            bssid = "10:01:02:03:04:05",
            station = "20:01:02:03:04:05",
            ssid = "LabNetwork",
        )
        assertFalse(PmkidVerifier.verify(captured, "LabNetwork", "correct horse battery staple"))
    }

    @Test
    fun `exports WPA01 line and importer distinguishes valid from all-zero`() {
        val valid = CapturedPmkid(
            pmkidHex = "00112233445566778899aabbccddeeff",
            bssid = "10:01:02:03:04:05",
            station = "20:01:02:03:04:05",
            ssid = "TestNet",
        )
        val zero = valid.copy(pmkidHex = "0".repeat(32))

        val validLine = Wpa22000Exporter.buildPmkidLine(valid)
        val zeroLine = Wpa22000Exporter.buildPmkidLine(zero)
        assertNotNull(validLine)
        assertNotNull(zeroLine)
        assertTrue(validLine!!.startsWith("WPA*01*00112233445566778899aabbccddeeff*"))

        val parsedValid = parseWpa22000(sequenceOf(validLine))
        assertEquals(1, parsedValid.pmkidCount)
        assertEquals(1, parsedValid.crackablePmkids.size)
        assertNull(parsedValid.records.single().error)

        val parsedZero = parseWpa22000(sequenceOf(zeroLine!!))
        assertEquals(1, parsedZero.pmkidCount)
        assertTrue(parsedZero.crackablePmkids.isEmpty())
        assertEquals("PMKID is all zero and cannot be verified", parsedZero.records.single().error)
    }

    @Test
    fun `verifier batch finds the matching candidate`() {
        val bssid = byteArrayOf(0x10, 1, 2, 3, 4, 5)
        val station = byteArrayOf(0x20, 1, 2, 3, 4, 5)
        val ssid = "LabNetwork"
        val pmk = WpaHandshakeVerifier.derivePmk("password123", ssid)
        val captured = CapturedPmkid(
            pmkidHex = PmkidVerifier.computePmkid(pmk, bssid, station).toHexLower(),
            bssid = bssid.toMacString(),
            station = station.toMacString(),
            ssid = ssid,
        )
        assertEquals(
            "password123",
            PmkidVerifier.verifyBatch(captured, ssid, listOf("nope1234", "password123")),
        )
    }

    private fun buildM1Frame(
        pmkid: ByteArray?,
        bssid: ByteArray = byteArrayOf(0x10, 1, 2, 3, 4, 5),
        station: ByteArray = byteArrayOf(0x20, 1, 2, 3, 4, 5),
        useKde: Boolean = true,
    ): ByteArray {
        val keyData = mutableListOf<Byte>()
        keyData.addAll(
            listOf(
                0x30, 0x14, 0x01, 0x00, 0x00, 0x0F, 0xAC, 0x04,
                0x01, 0x00, 0x00, 0x0F, 0xAC, 0x04,
                0x01, 0x00, 0x00, 0x0F, 0xAC, 0x02, 0x00, 0x00,
            ).map { it.toByte() },
        )
        if (useKde && pmkid != null) {
            keyData.addAll(listOf(0xDD, 0x14, 0x00, 0x0F, 0xAC, 0x04).map { it.toByte() })
            keyData.addAll(pmkid.toList())
        } else if (!useKde && pmkid != null) {
            // Replace the RSN IE above with one carrying a PMKID list.
            keyData.clear()
            keyData.addAll(
                listOf(
                    0x30, 0x26, 0x01, 0x00, 0x00, 0x0F, 0xAC, 0x04,
                    0x01, 0x00, 0x00, 0x0F, 0xAC, 0x04,
                    0x01, 0x00, 0x00, 0x0F, 0xAC, 0x02, 0x00, 0x00,
                    0x01, 0x00,
                ).map { it.toByte() },
            )
            keyData.addAll(pmkid.toList())
        }

        val eapolBody = MutableList<Byte>(95 + keyData.size) { 0 }
        eapolBody[0] = 2 // RSN key descriptor.
        eapolBody[1] = 0
        eapolBody[2] = 0x8A.toByte() // Pairwise + ACK + descriptor v2.
        eapolBody[5] = 1 // Replay counter.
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
        frame[3] = 0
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
        frame[3] = 0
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

    private fun ByteArray.toHexLower(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private fun ByteArray.toMacString(): String =
        joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
}
