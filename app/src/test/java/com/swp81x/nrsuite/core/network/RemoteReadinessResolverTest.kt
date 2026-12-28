package com.swp81x.nrsuite.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteReadinessResolverTest {
    private fun readyInput(
        expectedDeviceId: String = "NRABC123",
        apiKeyAvailable: Boolean = true,
        apiCheckKind: NetworkApiCheckKind = NetworkApiCheckKind.READY,
        networkModeConnectedToUsb: Boolean = false,
        networkModeRunning: Boolean = false,
        networkModeApiUp: Boolean = false,
        networkModeMode: String = "off",
        managementApConnected: Boolean? = true,
        onExpectedManagementNetwork: Boolean? = true,
        operationPhase: RemoteCaptureOperationPhase = RemoteCaptureOperationPhase.READY,
        activeRemoteFeature: Boolean = false,
        captureStatusReachable: Boolean = false,
    ) = RemoteReadinessInput(
        expectedDeviceId = expectedDeviceId,
        apiUrl = "http://192.168.4.1",
        apiKeyAvailable = apiKeyAvailable,
        networkModeConnectedToUsb = networkModeConnectedToUsb,
        networkModeRunning = networkModeRunning,
        networkModeApiUp = networkModeApiUp,
        networkModeMode = networkModeMode,
        apiCheckKind = apiCheckKind,
        activeRemoteFeature = activeRemoteFeature,
        operationPhase = operationPhase,
        captureStatusReachable = captureStatusReachable,
        managementApConnected = managementApConnected,
        onExpectedManagementNetwork = onExpectedManagementNetwork,
    )

    @Test
    fun `ready api check resolves ready`() {
        assertEquals(RemoteReadiness.READY, resolveRemoteReadiness(readyInput()))
    }

    @Test
    fun `missing device identity resolves not paired`() {
        assertEquals(
            RemoteReadiness.NOT_PAIRED,
            resolveRemoteReadiness(readyInput(expectedDeviceId = "   ")),
        )
    }

    @Test
    fun `missing key resolves api key missing`() {
        assertEquals(
            RemoteReadiness.API_KEY_MISSING,
            resolveRemoteReadiness(readyInput(apiKeyAvailable = false)),
        )
    }

    @Test
    fun `rejected key resolves api key missing`() {
        assertEquals(
            RemoteReadiness.API_KEY_MISSING,
            resolveRemoteReadiness(readyInput(apiCheckKind = NetworkApiCheckKind.UNAUTHORIZED)),
        )
        assertEquals(
            RemoteReadiness.API_KEY_MISSING,
            resolveRemoteReadiness(readyInput(apiCheckKind = NetworkApiCheckKind.KEY_MISMATCH)),
        )
    }

    @Test
    fun `usb reported remote mode off resolves remote mode off`() {
        assertEquals(
            RemoteReadiness.REMOTE_MODE_OFF,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.IDLE,
                    networkModeConnectedToUsb = true,
                    networkModeRunning = false,
                    networkModeApiUp = false,
                    networkModeMode = "off",
                ),
            ),
        )
    }

    @Test
    fun `phone without wifi resolves management ap not connected`() {
        assertEquals(
            RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.UNREACHABLE,
                    managementApConnected = false,
                    onExpectedManagementNetwork = null,
                ),
            ),
        )
    }

    @Test
    fun `wifi on another subnet resolves wrong network`() {
        assertEquals(
            RemoteReadiness.WRONG_NETWORK,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.UNREACHABLE,
                    managementApConnected = true,
                    onExpectedManagementNetwork = false,
                ),
            ),
        )
    }

    @Test
    fun `device mismatch at api url resolves wrong network`() {
        assertEquals(
            RemoteReadiness.WRONG_NETWORK,
            resolveRemoteReadiness(readyInput(apiCheckKind = NetworkApiCheckKind.DEVICE_MISMATCH)),
        )
    }

    @Test
    fun `active portal session blocks new capture`() {
        assertEquals(
            RemoteReadiness.ANOTHER_REMOTE_SESSION_ACTIVE,
            resolveRemoteReadiness(readyInput(activeRemoteFeature = true)),
        )
    }

    @Test
    fun `expected management ap outage suppresses unreachable errors`() {
        assertEquals(
            RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.UNREACHABLE,
                    managementApConnected = false,
                    operationPhase = RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP,
                ),
            ),
        )
        assertEquals(
            RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.UNREACHABLE,
                    operationPhase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
                ),
            ),
        )
    }

    @Test
    fun `unreachable api on expected wifi resolves device unreachable`() {
        assertEquals(
            RemoteReadiness.DEVICE_UNREACHABLE,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.UNREACHABLE,
                    managementApConnected = true,
                    onExpectedManagementNetwork = true,
                ),
            ),
        )
    }

    @Test
    fun `capture status reachability is accepted as ready without api poll`() {
        assertEquals(
            RemoteReadiness.READY,
            resolveRemoteReadiness(
                readyInput(
                    apiCheckKind = NetworkApiCheckKind.IDLE,
                    managementApConnected = true,
                    onExpectedManagementNetwork = true,
                    captureStatusReachable = true,
                ),
            ),
        )
    }

    @Test
    fun `builder uses profile active target and network snapshot`() {
        val input = buildRemoteReadinessInput(
            profile = NetworkProfile(
                expectedDeviceId = "NRDEVICE",
                apiUrl = "http://192.168.4.1",
            ),
            activeTargetDeviceId = "OTHER",
            networkStatus = NetworkModeStatus(
                connectedToUsb = true,
                running = true,
                mode = "ap",
                apiUp = true,
            ),
            apiCheck = NetworkApiCheckResult(
                kind = NetworkApiCheckKind.READY,
                detail = "ok",
            ),
            apiKeyAvailable = true,
            connectivity = RemoteManagementApConnectivity(
                wifiConnected = true,
                onExpectedManagementNetwork = true,
            ),
            operation = RemoteCaptureOperationState(
                phase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
            ),
            captureStatusReachable = true,
        )
        assertEquals("NRDEVICE", input.expectedDeviceId)
        assertTrue(input.networkModeConnectedToUsb)
        assertTrue(input.networkModeRunning)
        assertEquals(
            RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE,
            resolveRemoteReadiness(input),
        )
    }

    @Test
    fun `readiness copy is consistent and actionable`() {
        assertFalse(remoteReadinessCopy(RemoteReadiness.READY).blocksRemoteActions)
        assertTrue(remoteReadinessCopy(RemoteReadiness.API_KEY_MISSING).blocksRemoteActions)
        assertTrue(
            remoteReadinessCopy(RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED).showWifiSettings,
        )
        assertTrue(
            remoteReadinessCopy(RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE).message
                .contains("Waiting for the management AP"),
        )
    }

    @Test
    fun `ipv4 slash 24 helper validates octets and extracts management subnet`() {
        assertEquals("192.168.4", ipv4Slash24Prefix("192.168.4.23"))
        assertEquals(null, ipv4Slash24Prefix("192.168.999.1"))
        assertEquals("192.168.4", managementSubnetPrefix("http://192.168.4.1:80"))
        assertEquals(null, managementSubnetPrefix("not-a-url"))
    }
}
