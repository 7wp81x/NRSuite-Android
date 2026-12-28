package com.swp81x.nrsuite.core.handshake

import com.swp81x.nrsuite.core.wifi.PcapSsidParser
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.PmkidCaptureCollector
import com.swp81x.nrsuite.core.wpa.PmkidParser
import java.util.concurrent.ConcurrentHashMap

data class NrugochiPmkidFrameUpdate(
    val bssid: String,
    val pmkid: CapturedPmkid?,
    val m1Observed: Boolean,
    val status: AutoHandshakePmkidStatus,
)

/**
 * Multi-AP PMKID tracker for a single channel capture window.
 *
 * Beacons are retained per target so a valid M1 can be saved as a minimal
 * beacon+M1 PCAP, while an M1 without a PMKID KDE or an all-zero PMKID is
 * classified as not vulnerable so the target can fall back to handshake
 * capture.
 */
class NrugochiPmkidTracker(
    targets: List<Pair<String, String>>,
) {
    private val ssidsByKey: Map<String, String> = targets.associate { (bssid, ssid) ->
        normalizeBssidKey(bssid) to ssid
    }
    private val collectors: Map<String, PmkidCaptureCollector> =
        ssidsByKey.keys.associateWith { PmkidCaptureCollector() }
    private val statuses = ConcurrentHashMap<String, AutoHandshakePmkidStatus>().apply {
        ssidsByKey.keys.forEach { put(it, AutoHandshakePmkidStatus.NOT_ATTEMPTED) }
    }
    private val pmkids = ConcurrentHashMap<String, CapturedPmkid>()
    private val m1Seen = ConcurrentHashMap.newKeySet<String>()

    val targetKeys: Set<String> get() = ssidsByKey.keys

    fun onFrame(frame: ByteArray): List<NrugochiPmkidFrameUpdate> {
        val managementBssid = PcapSsidParser.parse(frame)?.bssid
            ?.takeIf { it.isNotBlank() }
        val m1 = PmkidParser.inspectM1(frame)
        val displayBssid = m1?.bssid ?: managementBssid
        val key = displayBssid?.let(::normalizeBssidKey)
        if (key == null || key !in collectors) return emptyList()

        val collector = collectors.getValue(key)
        val captured = collector.onFrame(frame, fallbackSsid = ssidsByKey[key].orEmpty())
        if (m1 != null) {
            m1Seen.add(key)
            if (captured != null) {
                pmkids[key] = captured
                statuses[key] = if (captured.isAllZero) {
                    AutoHandshakePmkidStatus.NOT_VULNERABLE
                } else {
                    AutoHandshakePmkidStatus.VULNERABLE
                }
            } else if (statuses[key] != AutoHandshakePmkidStatus.VULNERABLE) {
                statuses[key] = AutoHandshakePmkidStatus.NOT_VULNERABLE
            }
            return listOf(
                NrugochiPmkidFrameUpdate(
                    bssid = displayBssid ?: key,
                    pmkid = captured,
                    m1Observed = true,
                    status = statuses[key] ?: AutoHandshakePmkidStatus.NOT_VULNERABLE,
                ),
            )
        }
        return emptyList()
    }

    fun status(bssidKey: String): AutoHandshakePmkidStatus =
        statuses[normalizeBssidKey(bssidKey)] ?: AutoHandshakePmkidStatus.NOT_ATTEMPTED

    fun pmkid(bssidKey: String): CapturedPmkid? = pmkids[normalizeBssidKey(bssidKey)]

    fun m1Seen(bssidKey: String): Boolean = normalizeBssidKey(bssidKey) in m1Seen

    fun minimalFrames(bssidKey: String): List<ByteArray> =
        collectors[normalizeBssidKey(bssidKey)]?.minimalFrames().orEmpty()

    fun allDefinitive(): Boolean = targetKeys.all { key ->
        val status = status(key)
        status == AutoHandshakePmkidStatus.VULNERABLE ||
            status == AutoHandshakePmkidStatus.NOT_VULNERABLE
    }
}

private fun normalizeBssidKey(value: String): String =
    value.uppercase().replace(":", "").replace("-", "").trim()
