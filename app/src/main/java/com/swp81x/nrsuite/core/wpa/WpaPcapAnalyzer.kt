package com.swp81x.nrsuite.core.wpa

import com.swp81x.nrsuite.core.pcap.PcapReader
import com.swp81x.nrsuite.core.wifi.DetectedSsid
import com.swp81x.nrsuite.core.wifi.PcapRadiotapChannel
import com.swp81x.nrsuite.core.wifi.PcapSsidParser

data class WpaPmkidCandidate(
    val pmkid: CapturedPmkid,
    val detectedSsid: String? = null,
) {
    val effectiveSsid: String?
        get() = pmkid.ssid.trim().takeIf { it.isNotEmpty() }
            ?: detectedSsid?.trim()?.takeIf { it.isNotEmpty() }
}

data class WpaPcapAnalysis(
    val candidates: List<WpaHandshakeCandidate>,
    val detectedSsids: List<DetectedSsid>,
    val bssidChannels: Map<String, Int> = emptyMap(),
    val pmkidCandidates: List<WpaPmkidCandidate> = emptyList(),
) {
    val completeCandidates: List<WpaHandshakeCandidate>
        get() = candidates.filter { it.handshake.isComplete }
}

/**
 * Parse all complete M1/M2 exchanges and SSID advertisements from one capture.
 */
fun analyzeWpaPcap(reader: PcapReader): WpaPcapAnalysis {
    val collector = WpaHandshakeCollector()
    val pmkidCollector = PmkidCaptureCollector()
    val pmkidsByKey = LinkedHashMap<String, CapturedPmkid>()
    val detected = LinkedHashMap<String, DetectedSsid>()
    val bssidChannels = LinkedHashMap<String, Int>()
    reader.forEachPacket { frame ->
        collector.addFrame(frame)
        val channel = PcapRadiotapChannel.parse(frame)
        PcapSsidParser.parse(frame)?.let { ssid ->
            detected["${ssid.ssid}|${ssid.bssid}"] = ssid
            if (channel != null && ssid.bssid.isNotBlank()) {
                bssidChannels[ssid.bssid.uppercase()] = channel
            }
        }
        pmkidCollector.onFrame(frame)?.let { pmkid ->
            pmkidsByKey["${pmkid.bssid.uppercase()}|${pmkid.station.uppercase()}|${pmkid.pmkidHex}"] =
                pmkid
        }
        true
    }
    val ssidByBssid = linkedMapOf<String, String>()
    detected.values.forEach { entry ->
        if (entry.bssid.isNotBlank()) {
            ssidByBssid.putIfAbsent(entry.bssid.uppercase(), entry.ssid)
        }
    }
    val candidates = collector.finish().map { handshake ->
        WpaHandshakeCandidate(
            handshake = handshake,
            ssid = handshake.bssid?.toHexMac()?.let { ssidByBssid[it.uppercase()] },
        )
    }
    val pmkidCandidates = pmkidsByKey.values.map { pmkid ->
        val resolvedSsid = pmkid.ssid.trim().takeIf { it.isNotEmpty() }
            ?: ssidByBssid[pmkid.bssid.uppercase()]
        WpaPmkidCandidate(
            pmkid = pmkid.withSsid(resolvedSsid.orEmpty()),
            detectedSsid = resolvedSsid,
        )
    }
    return WpaPcapAnalysis(
        candidates = candidates,
        detectedSsids = detected.values.toList(),
        bssidChannels = bssidChannels,
        pmkidCandidates = pmkidCandidates,
    )
}

private fun ByteArray.toHexMac(): String =
    joinToString(":") { value -> "%02X".format(value.toInt() and 0xFF) }
