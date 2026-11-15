package com.swp81x.nrsuite.core.network

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkApiProtocolTest {
    @Test
    fun statusUrlNormalizesTrailingSlash() {
        assertEquals(
            "http://192.168.4.1:8080/api/v1/status",
            networkApiStatusUrl(" http://192.168.4.1:8080/ "),
        )
    }

    @Test
    fun identityUrlNormalizesTrailingSlash() {
        assertEquals(
            "http://192.168.4.1:8080/api/v1/identity",
            networkApiIdentityUrl("http://192.168.4.1:8080/"),
        )
    }

    @Test
    fun stopUrlNormalizesTrailingSlash() {
        assertEquals(
            "http://192.168.4.1:8080/api/v1/network/stop",
            networkApiStopUrl("http://192.168.4.1:8080/"),
        )
    }

    @Test
    fun statusUrlRejectsMissingScheme() {
        assertNull(networkApiStatusUrl("192.168.4.1:8080"))
    }

    @Test
    fun validPayloadBecomesReady() {
        val result = validateNetworkApiStatusPayload(
            JSONObject(
                """{"ok":true,"api_version":1,"device_id":"NRABC","network_api_key_id":"k1"}""",
            ),
            expectedDeviceId = "NRABC",
            expectedKeyId = "k1",
        )
        assertEquals(NetworkApiCheckKind.READY, result.kind)
        assertEquals("NRABC", result.deviceId)
        assertEquals("k1", result.keyId)
    }

    @Test
    fun wrongDeviceIsRejected() {
        val result = validateNetworkApiStatusPayload(
            JSONObject(
                """{"ok":true,"api_version":1,"device_id":"OTHER","network_api_key_id":"k1"}""",
            ),
            expectedDeviceId = "NRABC",
            expectedKeyId = "k1",
        )
        assertEquals(NetworkApiCheckKind.DEVICE_MISMATCH, result.kind)
    }

    @Test
    fun wrongApiVersionIsRejected() {
        val result = validateNetworkApiStatusPayload(
            JSONObject("""{"ok":true,"api_version":2,"device_id":"NRABC"}"""),
            expectedDeviceId = "NRABC",
            expectedKeyId = "k1",
        )
        assertEquals(NetworkApiCheckKind.VERSION_MISMATCH, result.kind)
    }

    @Test
    fun wrongKeyIdIsRejected() {
        val result = validateNetworkApiStatusPayload(
            JSONObject(
                """{"ok":true,"api_version":1,"device_id":"NRABC","network_api_key_id":"other"}""",
            ),
            expectedDeviceId = "NRABC",
            expectedKeyId = "k1",
        )
        assertEquals(NetworkApiCheckKind.KEY_MISMATCH, result.kind)
    }
}
