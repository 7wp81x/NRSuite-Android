package com.swp81x.nrsuite.core.wpa

/**
 * Material reconstructed through the Hashcat `.22000` code path before Pwn
 * Mode verification. PMKID material is rebuilt from a parsed WPA*01 line so
 * capture/export regressions are exercised by the same path used by the
 * cracker.
 */
data class Pmkid22000Material(
    val line: String,
    val ssid: String,
    val pmkid: CapturedPmkid,
)

object PwnMode22000 {
    fun buildPmkidMaterial(pmkid: CapturedPmkid): Pmkid22000Material? {
        if (!pmkid.isValid) return null
        if (pmkid.ssid.isBlank()) return null
        val line = Wpa22000Exporter.buildPmkidLine(pmkid) ?: return null
        val parsed = parseWpa22000(sequenceOf(line))
        val record = parsed.crackablePmkids.firstOrNull() ?: return null
        // SSID bytes are part of PMK derivation; never trim them here.
        val ssid = record.ssid?.takeIf { it.isNotBlank() } ?: return null
        val bssid = record.bssid?.takeIf { it.isNotBlank() } ?: return null
        val station = record.station?.takeIf { it.isNotBlank() } ?: return null
        val pmkidHex = record.pmkidHex?.takeIf { it.isNotBlank() } ?: return null
        return Pmkid22000Material(
            line = line,
            ssid = ssid,
            pmkid = CapturedPmkid(
                pmkidHex = pmkidHex,
                bssid = bssid,
                station = station,
                ssid = ssid,
                source = "pwn-mode-22000",
            ),
        )
    }

    /**
     * Rebuilds a captured handshake through WPA*02 export/import. Returns null
     * when the handshake cannot be represented, allowing callers to fall back
     * to the in-memory handshake.
     */
    fun roundTripHandshake(handshake: WpaHandshake, ssid: String): WpaHandshake? {
        val line = Wpa22000Exporter.buildLine(handshake, ssid) ?: return null
        return parseWpa22000(sequenceOf(line)).crackable.firstOrNull()?.handshake
    }
}
