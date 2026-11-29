package com.swp81x.nrsuite.core.hardware

/** Security labels from advertised AKM suites, never inferred from WPS alone. */
object NativeWifiSecurity {
    private val rsnOui = byteArrayOf(0, 0x0f, 0xac.toByte())
    private val wpaOui = byteArrayOf(0, 0x50, 0xf2.toByte())

    fun akmSuites(payload: ByteArray, rsn: Boolean): Set<Int>? {
        fun little(offset: Int) = (payload[offset].toInt() and 255) or
            ((payload[offset + 1].toInt() and 255) shl 8)
        if (payload.size < 8 || little(0) != 1) return null
        val pairwise = little(6)
        if (pairwise < 1 || pairwise > (payload.size - 8) / 4) return null
        var offset = 8 + pairwise * 4
        if (offset + 2 > payload.size) return null
        val count = little(offset)
        offset += 2
        if (count < 1 || count > (payload.size - offset) / 4) return null
        val oui = if (rsn) rsnOui else wpaOui
        return buildSet {
            repeat(count) {
                if ((0..2).all { index -> payload[offset + index] == oui[index] }) {
                    add(payload[offset + 3].toInt() and 255)
                }
                offset += 4
            }
        }
    }

    fun label(rsn: Set<Int>?, wpa: Set<Int>?, rsnPresent: Boolean, wpaPresent: Boolean, privacy: Boolean): String {
        if ((rsnPresent && rsn == null) || (wpaPresent && wpa == null)) return "PROTECTED"
        val rsnPsk = rsn?.any { it in setOf(2, 4, 6, 19) } == true
        val wpaPsk = wpa?.contains(2) == true
        val sae = rsn?.any { it in setOf(8, 9, 24, 25) } == true
        val enterprise = rsn?.any { it in setOf(1, 3, 5, 11, 12, 13, 14, 15, 16, 17) } == true || wpa?.contains(1) == true
        return when {
            enterprise -> if (rsnPresent) "WPA2-ENTERPRISE" else "WPA-ENTERPRISE"
            rsnPsk && sae -> "WPA2/WPA3-PSK"
            rsnPsk && wpaPsk -> "WPA/WPA2-PSK"
            rsnPsk -> "WPA2-PSK"
            wpaPsk -> "WPA-PSK"
            sae -> "WPA3-SAE"
            rsn?.contains(18) == true -> "OWE"
            rsnPresent || wpaPresent || privacy -> "PROTECTED"
            else -> "OPEN"
        }
    }

    fun iwLabel(rsnAuthentication: String?, wpaAuthentication: String?, rsnPresent: Boolean, wpaPresent: Boolean, privacy: Boolean): String {
        fun types(value: String?, rsn: Boolean): Set<Int>? {
            if (value == null) return null
            val text = value.uppercase()
            return buildSet {
                if (Regex("\\bPSK\\b").containsMatchIn(text)) add(2)
                if (rsn && Regex("\\bSAE\\b").containsMatchIn(text)) add(8)
                if (rsn && Regex("\\bOWE\\b").containsMatchIn(text)) add(18)
                if ("802.1X" in text || "SUITE-B" in text || "FILS" in text) add(1)
            }
        }
        return label(types(rsnAuthentication, true), types(wpaAuthentication, false), rsnPresent, wpaPresent, privacy)
    }
}
