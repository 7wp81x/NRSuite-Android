package com.swp81x.nrsuite.core.wifi

/** Extracts the radiotap channel field without depending on 802.11 payloads. */
object PcapRadiotapChannel {
    fun parse(frame: ByteArray): Int? {
        if (frame.size < 8) return null
        val radiotapLength = u16(frame, 2)
        if (radiotapLength < 8 || radiotapLength > frame.size) return null
        val present = u32(frame, 4)
        var offset = 8

        if (present and (1L shl 0) != 0L) {
            offset = align(offset, 8) + 8
        }
        if (present and (1L shl 1) != 0L) offset += 1
        if (present and (1L shl 2) != 0L) offset += 1
        if (present and (1L shl 3) != 0L) {
            offset = align(offset, 2)
            if (offset + 4 > radiotapLength) return null
            return channelForFrequency(u16(frame, offset))
        }
        return null
    }

    fun channelForFrequency(frequencyMhz: Int): Int? = when {
        frequencyMhz == 2484 -> 14
        frequencyMhz in 2412..2472 -> (frequencyMhz - 2407) / 5
        frequencyMhz in 5000..5895 -> (frequencyMhz - 5000) / 5
        else -> null
    }

    private fun align(value: Int, alignment: Int): Int =
        (value + alignment - 1) / alignment * alignment

    private fun u16(bytes: ByteArray, offset: Int): Int {
        if (offset + 1 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun u32(bytes: ByteArray, offset: Int): Long {
        if (offset + 3 >= bytes.size) return 0L
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }
}
