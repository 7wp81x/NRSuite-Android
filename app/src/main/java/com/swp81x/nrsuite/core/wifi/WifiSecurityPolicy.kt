package com.swp81x.nrsuite.core.wifi

/**
 * Security modes that cannot produce a WPA/WPA2/WPA3 EAPOL handshake or
 * PMKID. PMKID and handshake target pickers should hide these networks.
 */
fun isOpenOrWepWifiSecurity(security: String): Boolean {
    val normalized = security.trim().uppercase()
    if (normalized.isBlank()) return true
    return normalized == "OPEN" ||
        normalized == "NONE" ||
        normalized.startsWith("OPEN ") ||
        normalized.startsWith("OPEN-") ||
        normalized.startsWith("WEP") ||
        normalized.contains("OPEN")
}
