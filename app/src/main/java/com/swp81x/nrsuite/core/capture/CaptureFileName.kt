package com.swp81x.nrsuite.core.capture

fun sanitizeCaptureNamePart(value: String, maxLength: Int): String {
    val cleaned = value.trim()
        .replace(Regex("[^A-Za-z0-9._-]+"), "_")
        .trim('_', '.')
        .take(maxLength)
    return cleaned.ifBlank { "Unknown" }
}

fun targetCaptureFileName(ssid: String, bssid: String, handshake: Boolean): String {
    val prefix = if (handshake) "HS" else "C"
    val cleanSsid = sanitizeCaptureNamePart(ssid.ifBlank { "Unknown" }, 32)
    val bssidPrefix = bssid.replace(":", "").trim().uppercase().take(6)
        .ifBlank { "Unknown" }
    return "${prefix}_${cleanSsid}_${bssidPrefix}.pcap"
}

fun globalCaptureFileName(timestampMs: Long): String =
    "nrsuite_capture_$timestampMs.pcap"

fun targetPmkidCaptureFileName(ssid: String, bssid: String): String {
    val cleanSsid = sanitizeCaptureNamePart(ssid.ifBlank { "Unknown" }, 32)
    val bssidPrefix = bssid.replace(":", "").trim().uppercase().take(6)
        .ifBlank { "Unknown" }
    return "PMKID_${cleanSsid}_${bssidPrefix}.pcap"
}

fun targetPmkid22000FileName(ssid: String, bssid: String): String {
    val cleanSsid = sanitizeCaptureNamePart(ssid.ifBlank { "Unknown" }, 32)
    val bssidPrefix = bssid.replace(":", "").trim().uppercase().take(6)
        .ifBlank { "Unknown" }
    return "PMKID_${cleanSsid}_${bssidPrefix}.22000"
}

fun targetHandshake22000FileName(ssid: String, bssid: String): String {
    val cleanSsid = sanitizeCaptureNamePart(ssid.ifBlank { "Unknown" }, 32)
    val bssidPrefix = bssid.replace(":", "").trim().uppercase().take(6)
        .ifBlank { "Unknown" }
    return "HS_${cleanSsid}_${bssidPrefix}.22000"
}
