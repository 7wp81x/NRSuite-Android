package com.swp81x.nrsuite.core.wpa

import com.swp81x.nrsuite.core.wifi.PcapSsidParser
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * PMKID material captured from an access point M1 EAPOL-Key frame.
 *
 * [pmkidHex] is always 32 lowercase hex characters when present. All-zero
 * PMKIDs are retained so the capture/export pipeline can be tested against
 * routers that emit a PMKID KDE with a zero value; [isValid] is false for
 * those records and they must not be treated as crackable or as a successful
 * Auto Audit PMKID result.
 */
data class CapturedPmkid(
    val pmkidHex: String,
    val bssid: String,
    val station: String,
    val ssid: String = "",
    val keyDescriptorVersion: Int = 2,
    val capturedAtMs: Long = 0L,
    val source: String = "usb",
) {
    val hasPmkid: Boolean get() = pmkidHex.length == PMKID_HEX_LENGTH
    val isAllZero: Boolean get() = hasPmkid && pmkidHex.all { it == '0' }
    val isValid: Boolean get() = hasPmkid && !isAllZero

    fun pmkidBytes(): ByteArray? = decodeHexPmkid(pmkidHex, expectedBytes = 16)
    fun bssidBytes(): ByteArray? = decodeMacBytes(bssid)
    fun stationBytes(): ByteArray? = decodeMacBytes(station)

    /** Preserves SSID bytes exactly; PMK derivation is byte-sensitive. */
    fun withSsid(value: String): CapturedPmkid = copy(ssid = value)
}

data class PmkidM1Inspection(
    val bssid: String,
    val station: String,
    val keyDescriptorVersion: Int,
    val hasPmkid: Boolean,
)

/** Extracts PMKID KDEs from radiotap + 802.11 EAPOL-Key M1 frames. */
object PmkidParser {
    private data class ParsedM1(
        val bssid: String,
        val station: String,
        val keyDescriptorVersion: Int,
        val pmkid: ByteArray?,
    )

    fun parse(frame: ByteArray): CapturedPmkid? {
        val m1 = parseM1(frame) ?: return null
        val pmkid = m1.pmkid ?: return null
        return CapturedPmkid(
            pmkidHex = pmkid.toHexLower(),
            bssid = m1.bssid,
            station = m1.station,
            keyDescriptorVersion = m1.keyDescriptorVersion,
        )
    }

    /**
     * Returns M1 identity even when the frame does not carry a PMKID, so
     * multi-target hunters can classify M1-without-PMKID as a definitive
     * non-leaking result for the correct BSSID.
     */
    fun inspectM1(frame: ByteArray): PmkidM1Inspection? {
        val m1 = parseM1(frame) ?: return null
        return PmkidM1Inspection(
            bssid = m1.bssid,
            station = m1.station,
            keyDescriptorVersion = m1.keyDescriptorVersion,
            hasPmkid = m1.pmkid != null,
        )
    }

    /**
     * Returns true when the frame is a radiotap + 802.11 EAPOL-Key M1,
     * regardless of whether it carries a PMKID KDE/RSN IE.
     */
    fun isM1(frame: ByteArray): Boolean = parseM1(frame) != null

    private fun parseM1(frame: ByteArray): ParsedM1? {
        if (frame.size < RADIOTAP_MIN + 24) return null
        val radiotapLength = u16Le(frame, 2)
        if (radiotapLength < RADIOTAP_MIN || frame.size < radiotapLength + 24) return null
        val macBase = radiotapLength

        val fc0 = frame[macBase].toInt() and 0xFF
        if (((fc0 shr 2) and 0x03) != 2) return null // Data frame only.
        val fc1 = frame[macBase + 1].toInt() and 0xFF
        val toDs = (fc1 and 0x01) != 0
        val fromDs = (fc1 and 0x02) != 0
        var headerLength = if (toDs && fromDs) 30 else 24
        val subtype = (fc0 shr 4) and 0x0F
        if (subtype in 8..11) headerLength += 2

        val llcBase = macBase + headerLength
        val searchEnd = minOf(llcBase + 24, frame.size - 1)
        var etherTypeIndex = -1
        for (index in llcBase until searchEnd) {
            if (frame[index] == 0x88.toByte() && frame[index + 1] == 0x8E.toByte()) {
                etherTypeIndex = index
                break
            }
        }
        if (etherTypeIndex < 0) return null
        val eapolStart = etherTypeIndex + 2
        if (frame.size < eapolStart + 99) return null
        if ((frame[eapolStart + 1].toInt() and 0xFF) != 3) return null // EAPOL-Key.
        if ((frame[eapolStart + 4].toInt() and 0xFF) != 2) return null // RSN descriptor.

        val keyInfo = u16Be(frame, eapolStart + 5)
        val keyDescriptorVersion = keyInfo and 0x07
        val pairwise = (keyInfo and (1 shl 3)) != 0
        val ack = (keyInfo and (1 shl 7)) != 0
        val mic = (keyInfo and (1 shl 8)) != 0
        val secure = (keyInfo and (1 shl 9)) != 0
        val error = (keyInfo and (1 shl 10)) != 0
        if (!pairwise || !ack || mic || secure || error) return null

        val keyDataLength = u16Be(frame, eapolStart + 97)
        val keyDataStart = eapolStart + 99
        if (keyDataStart + keyDataLength > frame.size) return null
        val pmkid = if (keyDataLength > 0) {
            extractPmkid(frame, keyDataStart, keyDataStart + keyDataLength)
        } else {
            null
        }

        val addr1 = macString(frame, macBase + 4)
        val addr2Bytes = frame.copyOfRange(macBase + 10, macBase + 16)
        val addr3Bytes = frame.copyOfRange(macBase + 16, macBase + 22)
        val bssidBytes = if (addr2Bytes.contentEquals(addr3Bytes)) addr2Bytes else addr3Bytes
        return ParsedM1(
            bssid = macString(bssidBytes, 0),
            station = addr1,
            keyDescriptorVersion = keyDescriptorVersion,
            pmkid = pmkid,
        )
    }

    private fun extractPmkid(frame: ByteArray, start: Int, end: Int): ByteArray? {
        var offset = start
        while (offset + 2 <= end) {
            val elementId = frame[offset].toInt() and 0xFF
            val elementLength = frame[offset + 1].toInt() and 0xFF
            val dataStart = offset + 2
            if (dataStart + elementLength > end) return null

            if (elementId == 0xDD && elementLength >= 20) {
                // RSN PMKID KDE: DD 14 00 0F AC 04 <16-byte PMKID>.
                if (frame[dataStart] == 0x00.toByte() &&
                    frame[dataStart + 1] == 0x0F.toByte() &&
                    frame[dataStart + 2] == 0xAC.toByte() &&
                    frame[dataStart + 3] == 0x04.toByte()
                ) {
                    return frame.copyOfRange(dataStart + 4, dataStart + 20)
                }
            } else if (elementId == 0x30) {
                parseRsnIePmkid(frame, dataStart, elementLength)?.let { return it }
            }
            offset = dataStart + elementLength
        }
        return null
    }

    private fun parseRsnIePmkid(frame: ByteArray, start: Int, length: Int): ByteArray? {
        if (length < 10) return null
        val end = start + length
        var offset = start + 2 // RSN version.
        if (offset + 4 > end) return null
        offset += 4 // Group cipher suite.
        if (offset + 2 > end) return null
        val pairwiseCount = u16Le(frame, offset)
        offset += 2
        if (pairwiseCount > 16 || offset + pairwiseCount * 4 > end) return null
        offset += pairwiseCount * 4
        if (offset + 2 > end) return null
        val akmCount = u16Le(frame, offset)
        offset += 2
        if (akmCount > 16 || offset + akmCount * 4 > end) return null
        offset += akmCount * 4
        if (offset + 2 > end) return null
        offset += 2 // RSN capabilities.
        if (offset + 2 > end) return null
        val pmkidCount = u16Le(frame, offset)
        offset += 2
        if (pmkidCount == 0 || pmkidCount > 16 || offset + 16 > end) return null
        return frame.copyOfRange(offset, offset + 16)
    }

    private fun u16Le(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun u16Be(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or
            (bytes[offset + 1].toInt() and 0xFF)

    private fun macString(bytes: ByteArray, offset: Int): String =
        buildString(17) {
            for (index in 0 until 6) {
                if (index > 0) append(':')
                append("%02X".format(bytes[offset + index].toInt() and 0xFF))
            }
        }

    private const val RADIOTAP_MIN = 8
}

/**
 * Collects PMKID records and the minimal beacon + M1 frames needed to write a
 * self-contained PMKID capture. Beacon frames are retained by BSSID so an
 * EAPOL frame that arrives before the beacon can still be paired with it.
 */
class PmkidCaptureCollector {
    private val ssidByBssid = LinkedHashMap<String, String>()
    private val beaconByBssid = LinkedHashMap<String, ByteArray>()
    private var latestPmkid: CapturedPmkid? = null
    private var latestM1Frame: ByteArray? = null

    val latest: CapturedPmkid? get() = latestPmkid

    fun onFrame(frame: ByteArray, fallbackSsid: String = ""): CapturedPmkid? {
        PcapSsidParser.parse(frame)?.let { detected ->
            if (detected.bssid.isNotBlank()) {
                val key = detected.bssid.uppercase()
                ssidByBssid[key] = detected.ssid
                if (isBeacon(frame) && key !in beaconByBssid) {
                    if (beaconByBssid.size >= MAX_BEACONS) {
                        beaconByBssid.remove(beaconByBssid.keys.first())
                    }
                    beaconByBssid[key] = frame.copyOf()
                }
                val current = latestPmkid
                if (current != null &&
                    current.bssid.equals(detected.bssid, ignoreCase = true) &&
                    current.ssid.isBlank() && detected.ssid.isNotBlank()
                ) {
                    latestPmkid = current.withSsid(detected.ssid)
                    return latestPmkid
                }
            }
        }

        val parsed = PmkidParser.parse(frame) ?: return null
        val resolvedSsid = ssidByBssid[parsed.bssid.uppercase()]
            ?: fallbackSsid.takeIf { it.isNotEmpty() }
            ?: parsed.ssid
        val existing = latestPmkid
        val resolved = resolvedSsid.orEmpty()
        if (existing != null &&
            existing.pmkidHex == parsed.pmkidHex &&
            existing.bssid.equals(parsed.bssid, ignoreCase = true) &&
            existing.station.equals(parsed.station, ignoreCase = true) &&
            existing.ssid == resolved
        ) {
            latestM1Frame = frame.copyOf()
            return null
        }
        val record = parsed.copy(
            ssid = resolved,
            capturedAtMs = System.currentTimeMillis(),
        )
        latestPmkid = record
        latestM1Frame = frame.copyOf()
        return record
    }

    /** Returns [beacon, M1] for the latest captured PMKID, omitting missing beacon. */
    fun minimalFrames(): List<ByteArray> {
        val pmkid = latestPmkid ?: return emptyList()
        val beacon = beaconByBssid[pmkid.bssid.uppercase()]
        val m1 = latestM1Frame
        return buildList {
            if (beacon != null) add(beacon)
            if (m1 != null) add(m1)
        }
    }

    private fun isBeacon(frame: ByteArray): Boolean {
        if (frame.size < RADIOTAP_MIN + 24) return false
        val radiotapLength = (frame[2].toInt() and 0xFF) or
            ((frame[3].toInt() and 0xFF) shl 8)
        if (radiotapLength < RADIOTAP_MIN || frame.size < radiotapLength + 24) return false
        val fc0 = frame[radiotapLength].toInt() and 0xFF
        return ((fc0 shr 2) and 0x03) == 0 && ((fc0 shr 4) and 0x0F) == 8
    }

    private companion object {
        const val MAX_BEACONS = 16
        const val RADIOTAP_MIN = 8
    }
}

/** Offline PMKID verification for WPA2-PSK. */
object PmkidVerifier {
    private val PMKID_LABEL = "PMK Name".toByteArray(Charsets.US_ASCII)

    fun verify(pmkid: CapturedPmkid, ssid: String, passphrase: String): Boolean {
        if (!pmkid.isValid) return false
        if (ssid.isBlank() || ssid.toByteArray(Charsets.UTF_8).size > 32) return false
        if (!WpaHandshakeVerifier.isValidPassphrase(passphrase)) return false
        val target = pmkid.pmkidBytes() ?: return false
        val ap = pmkid.bssidBytes() ?: return false
        val station = pmkid.stationBytes() ?: return false
        val pmk = WpaHandshakeVerifier.derivePmk(passphrase, ssid)
        return computePmkid(pmk, ap, station).contentEquals(target)
    }

    internal fun verifyBatch(
        pmkid: CapturedPmkid,
        ssid: String,
        candidates: List<String>,
    ): String? = candidates.firstOrNull { verify(pmkid, ssid, it) }

    fun computePmkid(
        pmk: ByteArray,
        bssid: ByteArray,
        station: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(pmk, "HmacSHA1"))
        mac.update(PMKID_LABEL)
        mac.update(bssid)
        mac.update(station)
        return mac.doFinal().copyOfRange(0, 16)
    }
}

internal fun decodeHexPmkid(value: String, expectedBytes: Int? = null): ByteArray? {
    val clean = value.trim().replace(":", "").replace("-", "")
    if (clean.length % 2 != 0 || clean.any { it.digitToIntOrNull(16) == null }) return null
    val bytes = ByteArray(clean.length / 2) { index ->
        clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
    return if (expectedBytes == null || bytes.size == expectedBytes) bytes else null
}

internal fun decodeMacBytes(value: String): ByteArray? =
    decodeHexPmkid(value.trim().replace(":", "").replace("-", ""), expectedBytes = 6)

internal fun ByteArray.toHexLower(): String =
    joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }

private const val PMKID_HEX_LENGTH = 32
