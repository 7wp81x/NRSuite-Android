package com.swp81x.nrsuite.core.wpa

import java.nio.charset.StandardCharsets

/**
 * JNI bridge for the native PBKDF2/PTK/MIC verification hot loop.
 *
 * Candidate validation, handshake ownership, progress, pause/stop, and result
 * persistence stay in Kotlin. This object receives one bounded, pre-validated
 * batch at a time.
 */
internal object NativeWpaCracker {
    private const val MAX_EAPOL_BYTES = 2048

    private val nativeReady: Boolean by lazy {
        runCatching {
            System.loadLibrary("nrsuitewpa")
            selfTestNative()
        }.getOrDefault(false)
    }

    val isAvailable: Boolean
        get() = nativeReady

    /**
     * Returns the matching candidate from [candidates], or null when none match.
     * Throws if the native bridge reports invalid input or an unexpected state.
     */
    fun verifyBatch(
        handshake: WpaHandshake,
        ssid: String,
        candidates: List<String>,
    ): String? {
        if (!nativeReady || candidates.isEmpty() || !handshake.isComplete) return null
        if (handshake.keyDescriptorVersion != 2) return null

        val ssidBytes = ssid.toByteArray(StandardCharsets.UTF_8)
        val bssid = handshake.bssid ?: return null
        val station = handshake.station ?: return null
        val aNonce = handshake.aNonce ?: return null
        val sNonce = handshake.sNonce ?: return null
        val eapol = handshake.eapolM2 ?: return null
        val mic = handshake.mic ?: return null
        if (ssidBytes.size !in 1..32 ||
            bssid.size != 6 ||
            station.size != 6 ||
            aNonce.size != 32 ||
            sNonce.size != 32 ||
            eapol.size !in 97..MAX_EAPOL_BYTES ||
            mic.size != 16
        ) {
            return null
        }

        val valid = ArrayList<Pair<String, ByteArray>>(candidates.size)
        for (candidate in candidates) {
            val bytes = candidate.toByteArray(StandardCharsets.UTF_8)
            if (bytes.size in 8..63) {
                valid.add(candidate to bytes)
            }
        }
        if (valid.isEmpty()) return null

        var totalBytes = 0
        for ((_, bytes) in valid) {
            totalBytes += bytes.size
        }
        val packed = ByteArray(totalBytes)
        val offsets = IntArray(valid.size + 1)
        var cursor = 0
        for (index in valid.indices) {
            offsets[index] = cursor
            val bytes = valid[index].second
            bytes.copyInto(packed, cursor)
            cursor += bytes.size
        }
        offsets[valid.size] = cursor

        val matchIndex = verifyBatchNative(
            ssid = ssidBytes,
            bssid = bssid,
            station = station,
            aNonce = aNonce,
            sNonce = sNonce,
            eapol = eapol,
            mic = mic,
            keyVersion = handshake.keyDescriptorVersion,
            candidates = packed,
            offsets = offsets,
        )
        return when {
            matchIndex == -1 -> null
            matchIndex in valid.indices -> valid[matchIndex].first
            else -> error("Native WPA verifier returned invalid match index $matchIndex")
        }
    }

    @Suppress("unused")
    private external fun selfTestNative(): Boolean

    @Suppress("unused")
    private external fun verifyBatchNative(
        ssid: ByteArray,
        bssid: ByteArray,
        station: ByteArray,
        aNonce: ByteArray,
        sNonce: ByteArray,
        eapol: ByteArray,
        mic: ByteArray,
        keyVersion: Int,
        candidates: ByteArray,
        offsets: IntArray,
    ): Int
}
