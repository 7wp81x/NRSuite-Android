package com.swp81x.nrsuite.core.cc1101

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Cc1101ModelsTest {
    @Test
    fun frameParserKeepsBoundedBinArrays() {
        val event = JSONObject()
            .put("seq", 12L)
            .put("start_mhz", 425.0)
            .put("end_mhz", 450.0)
            .put("active_bins", 3)
            .put("peak_bin", 44)
            .put("peak_freq_mhz", 433.92)
            .put("peak_rssi_dbm", -61)
            .put("levels", org.json.JSONArray(listOf(0, 20, 70)))
            .put("rssi_dbm", org.json.JSONArray(listOf(-100, -80, -60)))
        val frame = parseCc1101SpectrumFrame(event, receivedAtMs = 99L)
        assertEquals(12L, frame.sequence)
        assertEquals(CC1101_BINS, frame.levels.size)
        assertEquals(CC1101_BINS, frame.rssiDbm.size)
        assertEquals(70, frame.levels[2])
        assertEquals(-60, frame.rssiDbm[2])
        assertEquals(433.92f, frame.peakFreqMhz)
        assertEquals(99L, frame.receivedAtMs)
    }

    @Test
    fun pinParserRequiresSharedHeaderFields() {
        val pins = parseCc1101Pins(
            JSONObject()
                .put("sck", 1)
                .put("miso", 5)
                .put("mosi", 0)
                .put("csn", 4)
                .put("gdo0", 3),
        )
        assertTrue(pins?.configured == true)
        assertEquals(3, pins?.gdo0)
        assertFalse(parseCc1101Pins(JSONObject().put("sck", 1))?.configured == true)
    }

    @Test
    fun frameBufferStaysBounded() {
        val frame = Cc1101SpectrumFrame(
            sequence = 1,
            uptimeMs = 1,
            startMhz = 425f,
            endMhz = 450f,
            activeBins = 1,
            peakBin = 1,
            peakFreqMhz = 433f,
            peakRssiDbm = -70,
            levels = List(CC1101_BINS) { 0 },
            rssiDbm = List(CC1101_BINS) { -100 },
            receivedAtMs = 1,
        )
        var frames = emptyList<Cc1101SpectrumFrame>()
        repeat(CC1101_FRAME_LIMIT + 10) { index ->
            frames = appendBoundedCc1101Frame(frames, frame.copy(sequence = index.toLong()))
        }
        assertEquals(CC1101_FRAME_LIMIT, frames.size)
    }
}
