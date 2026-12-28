package com.swp81x.nrsuite.ui

import com.swp81x.nrsuite.ui.util.compactWifiBandLabel
import com.swp81x.nrsuite.ui.util.signalQualityBars
import com.swp81x.nrsuite.ui.util.signalQualityLabel
import com.swp81x.nrsuite.ui.util.wifiMetadataLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkTargetPresentationTest {
    @Test
    fun `signal proximity labels use practical RSSI thresholds`() {
        assertEquals("Excellent", signalQualityLabel(-40))
        assertEquals("Excellent", signalQualityLabel(-55))
        assertEquals("Good", signalQualityLabel(-56))
        assertEquals("Good", signalQualityLabel(-67))
        assertEquals("Fair", signalQualityLabel(-68))
        assertEquals("Fair", signalQualityLabel(-78))
        assertEquals("Weak", signalQualityLabel(-79))
        assertEquals("Weak", signalQualityLabel(-88))
        assertEquals("Very weak", signalQualityLabel(-89))
        assertEquals("Very weak", signalQualityLabel(-95))
    }

    @Test
    fun `signal bars follow the same quality bands`() {
        assertEquals(4, signalQualityBars(-55))
        assertEquals(3, signalQualityBars(-67))
        assertEquals(2, signalQualityBars(-78))
        assertEquals(1, signalQualityBars(-88))
        assertEquals(0, signalQualityBars(-89))
    }

    @Test
    fun `wifi metadata uses compact band and channel labels`() {
        assertEquals("2.4GHz", compactWifiBandLabel(1))
        assertEquals("2.4GHz", compactWifiBandLabel(14))
        assertEquals("5GHz", compactWifiBandLabel(36))
        assertEquals("5GHz", compactWifiBandLabel(149))
        assertEquals("2.4GHz · ch 6", wifiMetadataLabel(6))
        assertEquals("5GHz · ch 36", wifiMetadataLabel(36))
    }
}
