package com.swp81x.nrsuite.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteModeLifecycleTest {
    private val profile = NetworkProfile(
        mode = NetworkModeSelection.ACCESS_POINT,
        ssid = "NRSuite-ABCD",
        apiUrl = "http://192.168.4.1",
        expectedDeviceId = "NRABCD",
    )

    @Test
    fun `remote mode stopped while usb connected`() {
        val result = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(
                connectedToUsb = true,
                running = false,
                mode = "off",
                apiUp = false,
            ),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.REMOTE_MODE_OFF,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = false,
        )
        assertEquals(RemoteModeLifecycle.REMOTE_MODE_STOPPED, result.lifecycle)
        assertEquals("NRABCD", result.pairedDeviceLabel)
    }

    @Test
    fun `starting state is explicit`() {
        val result = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(connectedToUsb = true, running = true, apiUp = false),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED,
            operation = RemoteCaptureOperationState(),
            starting = true,
            managementApConnected = false,
        )
        assertEquals(RemoteModeLifecycle.STARTING_MANAGEMENT_AP, result.lifecycle)
    }

    @Test
    fun `api listening and phone connected states are distinguished`() {
        val listening = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(
                connectedToUsb = true,
                running = true,
                mode = "ap",
                ssid = "NRSuite-ABCD",
                apiUp = true,
            ),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = false,
        )
        assertEquals(RemoteModeLifecycle.MANAGEMENT_AP_NOT_CONNECTED, listening.lifecycle)
        assertTrue(listening.showWifiSettings)

        val connected = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(
                running = true,
                mode = "ap",
                apiUp = true,
            ),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = true,
        )
        assertEquals(RemoteModeLifecycle.MANAGEMENT_AP_CONNECTED, connected.lifecycle)
    }

    @Test
    fun `api key missing is visually distinct from transport state`() {
        val result = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(connectedToUsb = true, running = true, apiUp = true),
            apiKeyAvailable = false,
            apiKeyId = "",
            readiness = RemoteReadiness.API_KEY_MISSING,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = true,
        )
        assertEquals(RemoteModeLifecycle.API_KEY_MISSING, result.lifecycle)
        assertEquals(RemoteModeLifecycleSeverity.WARNING, result.severity)
        assertTrue(result.detail.contains("API key"))
    }

    @Test
    fun `capture outage and reconnect states take precedence`() {
        val offline = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(running = true, mode = "ap", apiUp = true),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE,
            operation = RemoteCaptureOperationState(
                phase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
            ),
            starting = false,
            managementApConnected = false,
        )
        assertEquals(RemoteModeLifecycle.CAPTURE_AP_TEMPORARILY_OFFLINE, offline.lifecycle)

        val reconnecting = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(running = true, mode = "ap", apiUp = true),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE,
            operation = RemoteCaptureOperationState(
                phase = RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP,
            ),
            starting = false,
            managementApConnected = false,
        )
        assertEquals(RemoteModeLifecycle.RECONNECTING, reconnecting.lifecycle)
        assertTrue(reconnecting.showWifiSettings)
    }

    @Test
    fun `paired device falls back consistently to active target`() {
        val result = resolveRemoteModeLifecycle(
            profile = NetworkProfile(expectedDeviceId = ""),
            status = NetworkModeStatus(),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = true,
            activeTargetDeviceId = "nrtarget9",
        )
        assertEquals("NRTARGET9", result.pairedDeviceLabel)
        assertFalse(result.showWifiSettings)
    }
    @Test
    fun `wrong network and unreachable api are visually distinct errors`() {
        val wrong = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(running = true, mode = "ap", apiUp = true),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.WRONG_NETWORK,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = true,
        )
        assertEquals(RemoteModeLifecycle.WRONG_NETWORK, wrong.lifecycle)
        assertEquals(RemoteModeLifecycleSeverity.ERROR, wrong.severity)

        val unreachable = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(running = true, mode = "ap", apiUp = true),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.DEVICE_UNREACHABLE,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = true,
        )
        assertEquals(RemoteModeLifecycle.DEVICE_UNREACHABLE, unreachable.lifecycle)
        assertEquals(RemoteModeLifecycleSeverity.ERROR, unreachable.severity)
    }

    @Test
    fun `api listening state is used when usb confirms listener but phone wifi is unknown`() {
        val result = resolveRemoteModeLifecycle(
            profile = profile,
            status = NetworkModeStatus(
                connectedToUsb = true,
                running = true,
                mode = "ap",
                ssid = "NRSuite-ABCD",
                apiUp = true,
            ),
            apiKeyAvailable = true,
            apiKeyId = "k1",
            readiness = RemoteReadiness.READY,
            operation = RemoteCaptureOperationState(),
            starting = false,
            managementApConnected = null,
        )
        assertEquals(RemoteModeLifecycle.API_LISTENING, result.lifecycle)
        assertTrue(result.detail.contains("listening"))
    }

}
