package com.swp81x.nrsuite.core.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PcapRadiotapChannelTest {
    @Test
    fun `converts common 2_4 and 5 ghz frequencies`() {
        assertEquals(1, PcapRadiotapChannel.channelForFrequency(2412))
        assertEquals(6, PcapRadiotapChannel.channelForFrequency(2437))
        assertEquals(14, PcapRadiotapChannel.channelForFrequency(2484))
        assertEquals(36, PcapRadiotapChannel.channelForFrequency(5180))
        assertNull(PcapRadiotapChannel.channelForFrequency(1000))
    }

    @Test
    fun `parses radiotap channel field`() {
        val frame = ByteArray(20)
        frame[2] = 12
        frame[4] = 0x08
        frame[8] = (2437 and 0xFF).toByte()
        frame[9] = ((2437 shr 8) and 0xFF).toByte()
        assertEquals(6, PcapRadiotapChannel.parse(frame))
    }
}
