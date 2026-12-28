package com.swp81x.nrsuite.core.wpa

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PwnMode22000Test {

    @Test
    fun `PMKID material round trips through WPA01 and verifies with WpaCracker`() {
        val captured = knownPmkid(SSID, PASSWORD)
        val material = PwnMode22000.buildPmkidMaterial(captured)

        assertNotNull(material)
        assertEquals(SSID, material!!.ssid)
        assertEquals(Wpa22000Exporter.buildPmkidLine(captured), material.line)

        val found = runBlocking {
            WpaCracker.crackPmkid(
                pmkid = material.pmkid,
                ssid = material.ssid,
                wordlist = "wrong-1\nwrong-2\n$PASSWORD\n".reader().buffered(),
                shouldStop = { false },
                onProgress = {},
            )
        }
        assertEquals(PASSWORD, found)
    }

    @Test
    fun `PMKID 22000 round trip preserves exact ssid bytes including spaces`() {
        val spaced = " Lab Net "
        val captured = knownPmkid(spaced, PASSWORD)
        val material = PwnMode22000.buildPmkidMaterial(captured)

        assertNotNull(material)
        assertEquals(spaced, material!!.ssid)
        assertTrue(PmkidVerifier.verify(material.pmkid, material.ssid, PASSWORD))
    }

    @Test
    fun `all-zero malformed and blank-ssid PMKIDs cannot enter pwn mode`() {
        assertNull(
            PwnMode22000.buildPmkidMaterial(
                knownPmkid(SSID, PASSWORD).copy(pmkidHex = "0".repeat(32)),
            ),
        )
        assertNull(
            PwnMode22000.buildPmkidMaterial(
                knownPmkid(SSID, PASSWORD).copy(pmkidHex = "z".repeat(32)),
            ),
        )
        assertNull(
            PwnMode22000.buildPmkidMaterial(knownPmkid(SSID, PASSWORD).copy(ssid = "   ")),
        )
        assertNull(
            PwnMode22000.buildPmkidMaterial(knownPmkid(SSID, PASSWORD).copy(bssid = "bad-mac")),
        )
    }

    @Test
    fun `handshake material can round trip through WPA02`() {
        val handshake = sampleHandshake()
        val rebuilt = PwnMode22000.roundTripHandshake(handshake, "TestNetwork")

        assertNotNull(rebuilt)
        assertTrue(rebuilt!!.isComplete)
        assertNotNull(rebuilt.aNonce)
        assertNotNull(rebuilt.sNonce)
        assertEquals(handshake.aNonce?.toList(), rebuilt.aNonce?.toList())
        assertEquals(handshake.sNonce?.toList(), rebuilt.sNonce?.toList())
    }

    private fun knownPmkid(ssid: String, password: String): CapturedPmkid {
        val pmk = WpaHandshakeVerifier.derivePmk(password, ssid)
        return CapturedPmkid(
            pmkidHex = PmkidVerifier.computePmkid(pmk, BSSID, STATION)
                .joinToString("") { "%02x".format(it.toInt() and 0xFF) },
            bssid = BSSID.joinToString(":") { "%02X".format(it.toInt() and 0xFF) },
            station = STATION.joinToString(":") { "%02X".format(it.toInt() and 0xFF) },
            ssid = ssid,
        )
    }

    private fun sampleHandshake(): WpaHandshake {
        val aNonce = ByteArray(32) { (it + 1).toByte() }
        val sNonce = ByteArray(32) { (it + 33).toByte() }
        val mic = ByteArray(16) { (it + 7).toByte() }
        val eapol = ByteArray(117) { (it + 1).toByte() }
        eapol[5] = 0x00
        eapol[6] = 0x02 // RSN key descriptor version 2
        sNonce.copyInto(eapol, destinationOffset = 17)
        mic.copyInto(eapol, destinationOffset = 81)
        return WpaHandshake(
            m1Bssid = BSSID,
            m1Station = STATION,
            aNonce = aNonce,
            m1ReplayCounter = 1L,
            m2Bssid = BSSID,
            m2Station = STATION,
            sNonce = sNonce,
            eapolM2 = eapol,
            mic = mic,
            m2ReplayCounter = 1L,
            keyDescriptorVersion = 2,
        )
    }

    private companion object {
        const val SSID = "LabNetwork"
        const val PASSWORD = "password123"
        val BSSID = byteArrayOf(0x10, 1, 2, 3, 4, 5)
        val STATION = byteArrayOf(0x20, 1, 2, 3, 4, 5)
    }
}
