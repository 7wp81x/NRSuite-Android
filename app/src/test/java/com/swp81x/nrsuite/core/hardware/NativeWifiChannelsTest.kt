package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeWifiChannelsTest {
    @Test fun hopsUseDriverChannelsAndRespectDisabledAndSelectedBand() {
        val table="""
            * 2412 MHz [1] (20.0 dBm)
            * 2437 MHz [6] (20.0 dBm)
            * 2472 MHz [13] (disabled)
            * 5180 MHz [36] (20.0 dBm) (no IR)
            * 5955 MHz [1] (20.0 dBm)
        """.trimIndent()
        assertEquals(listOf(1,6),NativeWifiChannels.available(table,"2g"))
        assertEquals(listOf(36),NativeWifiChannels.available(table,"5g"))
        assertEquals(listOf(1,6,36),NativeWifiChannels.available(table,"auto"))
    }
}
