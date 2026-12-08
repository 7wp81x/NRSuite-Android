package com.swp81x.nrsuite.core.wpa

import androidx.test.ext.junit.runners.AndroidJUnit4
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeWpaCrackerTest {
    @Test
    fun nativeBatchFindsKnownPassword() {
        assertTrue(NativeWpaCracker.isAvailable)
        val handshake = knownHandshake()
        val candidates = listOf("wrong-password", "another-wrong", "correct-horse")
        assertEquals(
            "correct-horse",
            NativeWpaCracker.verifyBatch(handshake, "TestNetwork", candidates),
        )
    }

    @Test
    fun benchmarkReturnsPositiveRates() = runBlocking {
        assertTrue(NativeWpaCracker.isAvailable)
        val result = WpaCrackerBenchmarkRunner.run(durationSeconds = 1, workerCount = 1)
        assertNotNull(result)
        assertTrue(result!!.kotlinCandidatesPerSecond > 0.0)
        assertTrue(result.nativeCandidatesPerSecond > 0.0)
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

    private companion object {
        private const val MIC_OFFSET = 81
    }
}
