package com.swp81x.nrsuite.core.wpa

import javax.crypto.Mac
import kotlinx.coroutines.runBlocking
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WpaCrackerTest {

    @Test
    fun `finds the known password in a wordlist`() {
        val bssid = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte())
        val station = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val aNonce = ByteArray(32) { (it + 1).toByte() }
        val sNonce = ByteArray(32) { (it + 33).toByte() }
        val ssid = "TestNetwork"
        val password = "correct-horse"

        val pmk = WpaHandshakeVerifier.derivePmk(password, ssid)
        val ptk = WpaHandshakeVerifier.derivePtk(pmk, bssid, station, aNonce, sNonce)
        val kck = ptk.copyOfRange(0, 16)
        val eapolM2 = ByteArray(100)
        val mic = hmacSha1(kck, eapolM2).copyOf(16)
        System.arraycopy(mic, 0, eapolM2, MIC_OFFSET, 16)

        val handshake = WpaHandshake(
            m1Bssid = bssid,
            m1Station = station,
            aNonce = aNonce,
            m1ReplayCounter = 1L,
            m2Bssid = bssid,
            m2Station = station,
            sNonce = sNonce,
            eapolM2 = eapolM2,
            mic = mic,
            m2ReplayCounter = 1L,
            keyDescriptorVersion = 2,
        )
        assertTrue(handshake.isComplete)

        val wordlist = "wrong-password\nanother-wrong\n$password\n".reader().buffered()
        val found = runBlocking {
            WpaCracker.crack(
                handshake = handshake,
                ssid = ssid,
                wordlist = wordlist,
                shouldStop = { false },
                onProgress = {},
            )
        }

        assertEquals(password, found)
    }

    @Test
    fun `finds a password after more than one kotlin batch`() {
        val handshake = knownHandshake()
        val wordlist = buildString {
            for (index in 0 until 130) {
                append("wrong-password-")
                append(index)
                append('\n')
            }
            append("correct-horse\n")
        }.reader().buffered()

        val found = runBlocking {
            WpaCracker.crack(
                handshake = handshake,
                ssid = "TestNetwork",
                wordlist = wordlist,
                shouldStop = { false },
                backend = WpaCrackerBackend.KOTLIN,
                onProgress = {},
            )
        }

        assertEquals("correct-horse", found)
    }

    @Test
    fun `finds the known password by PMKID verification`() {
        val bssid = byteArrayOf(
            0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(),
            0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte(),
        )
        val station = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val ssid = "TestNetwork"
        val password = "correct-horse"
        val pmk = WpaHandshakeVerifier.derivePmk(password, ssid)
        val pmkid = CapturedPmkid(
            pmkidHex = PmkidVerifier.computePmkid(pmk, bssid, station)
                .joinToString("") { "%02x".format(it.toInt() and 0xFF) },
            bssid = bssid.joinToString(":") { "%02X".format(it.toInt() and 0xFF) },
            station = station.joinToString(":") { "%02X".format(it.toInt() and 0xFF) },
            ssid = ssid,
        )
        val wordlist = "wrong-password\nanother-wrong\n$password\n".reader().buffered()

        val found = runBlocking {
            WpaCracker.crackPmkid(
                pmkid = pmkid,
                ssid = ssid,
                wordlist = wordlist,
                shouldStop = { false },
                onProgress = {},
            )
        }

        assertEquals(password, found)
    }

    @Test
    fun `does not crack an all-zero PMKID`() {
        val pmkid = CapturedPmkid(
            pmkidHex = "0".repeat(32),
            bssid = "AA:BB:CC:DD:EE:FF",
            station = "11:22:33:44:55:66",
            ssid = "TestNetwork",
        )
        val found = runBlocking {
            WpaCracker.crackPmkid(
                pmkid = pmkid,
                ssid = "TestNetwork",
                wordlist = "correct-horse\n".reader().buffered(),
                shouldStop = { false },
                onProgress = {},
            )
        }
        assertEquals(null, found)
    }

    private fun knownHandshake(): WpaHandshake {
        val bssid = byteArrayOf(
            0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(),
            0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte(),
        )
        val station = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val aNonce = ByteArray(32) { (it + 1).toByte() }
        val sNonce = ByteArray(32) { (it + 33).toByte() }
        val pmk = WpaHandshakeVerifier.derivePmk("correct-horse", "TestNetwork")
        val ptk = WpaHandshakeVerifier.derivePtk(pmk, bssid, station, aNonce, sNonce)
        val eapolM2 = ByteArray(100)
        val mic = hmacSha1(ptk.copyOfRange(0, 16), eapolM2).copyOf(16)
        System.arraycopy(mic, 0, eapolM2, MIC_OFFSET, mic.size)
        return WpaHandshake(
            m1Bssid = bssid,
            m1Station = station,
            aNonce = aNonce,
            m1ReplayCounter = 1L,
            m2Bssid = bssid,
            m2Station = station,
            sNonce = sNonce,
            eapolM2 = eapolM2,
            mic = mic,
            m2ReplayCounter = 1L,
            keyDescriptorVersion = 2,
        )
    }

    private fun hmacSha1(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        return mac.doFinal(data)
    }

    companion object {
        private const val MIC_OFFSET = 81
    }
}
