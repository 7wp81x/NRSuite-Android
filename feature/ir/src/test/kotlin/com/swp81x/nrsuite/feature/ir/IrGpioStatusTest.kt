package com.swp81x.nrsuite.feature.ir

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IrGpioStatusTest {
    @Test
    fun parsesRemoteIrGpioStatusAndSafePins() {
        val json = JSONObject().apply {
            put("ok", true)
            put("ir_tx_gpio", 4)
            put("ir_rx_gpio", 5)
            put("ir_rx_active", true)
            put("ir_tx_gpios", JSONArray().put(4).put(12).put(13))
            put("ir_rx_gpios", JSONArray().put(5).put(12).put(13))
        }

        val status = parseIrGpioStatus(json)

        assertEquals(4, status.txGpio)
        assertEquals(5, status.rxGpio)
        assertTrue(status.rxActive)
        assertEquals(listOf(4, 12, 13), status.txGpios)
        assertEquals(listOf(5, 12, 13), status.rxGpios)
    }

    @Test
    fun defaultsUnsetRemotePinsSafely() {
        val status = parseIrGpioStatus(JSONObject())

        assertEquals(-1, status.txGpio)
        assertEquals(-1, status.rxGpio)
        assertFalse(status.rxActive)
        assertTrue(status.txGpios.isEmpty())
        assertTrue(status.rxGpios.isEmpty())
    }
}
