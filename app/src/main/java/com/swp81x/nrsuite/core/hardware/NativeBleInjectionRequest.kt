package com.swp81x.nrsuite.core.hardware

/** Legacy BLE requests only. The root helper independently checks the same wire limits. */
data class NativeBleInjectionRequest(
    val mode: String = "advertising",
    val pdu: String,
    val count: Int = 1,
    val intervalMs: Int = 1000,
    val channel: Int = 37,
    val accessAddress: String = "",
    val crcInit: String = "",
    val channelMap: String = "",
    val hopInterval: Int = 24,
    val hopIncrement: Int = 5,
) {
    fun validated(): NativeBleInjectionRequest {
        require(mode in setOf("advertising", "peripheral", "central")) { "Choose a BLE injection mode" }
        val hex = pdu.filterNot(Char::isWhitespace).uppercase()
        require(hex.length in 4..78 && hex.length % 2 == 0 && hex.all { it in "0123456789ABCDEF" }) {
            "Supply a complete legacy BLE PDU as hexadecimal bytes"
        }
        val bytes = hex.chunked(2).map { it.toInt(16) }
        require(bytes[1] == bytes.size - 2) { "The PDU length byte must match its payload" }
        require(count in 1..20 && intervalMs in 100..1000) { "Use 1-20 packets spaced 100-1000 ms apart" }
        if (mode == "advertising") {
            val kind = bytes[0] and 15
            require(channel in 37..39) { "Legacy advertising uses channel 37, 38 or 39" }
            require(kind in setOf(0, 1, 2, 4, 6) && bytes[1] in 6..37 && (kind != 1 || bytes[1] == 12)) {
                "Supply a legacy advertising PDU including its advertiser address"
            }
        } else {
            require(bytes.size <= 29 && (bytes[0] and 3) != 0 && (bytes[0] and 0xE0) == 0) {
                "Connection injection accepts up to 27 legacy payload bytes"
            }
            require(Regex("[0-9a-fA-F]{8}").matches(accessAddress)) { "Supply the selected connection access address" }
            require(accessAddress.toLong(16) !in setOf(0L, 0xffffffffL, 0x8e89bed6L)) { "Supply a data connection access address" }
            require(Regex("[0-9a-fA-F]{6}").matches(crcInit)) { "Supply the selected connection CRC initialization value" }
            require(Regex("[0-9a-fA-F]{10}").matches(channelMap)) { "Supply the selected connection channel map" }
            val map = channelMap.toLong(16)
            require((map ushr 37) == 0L && java.lang.Long.bitCount(map) >= 2) { "The channel map needs at least two data channels" }
            require(hopInterval in 6..3200 && hopIncrement in 5..16) { "Use interval 6-3200 and hop increment 5-16" }
        }
        return copy(pdu = hex)
    }
}
