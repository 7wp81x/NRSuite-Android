package com.swp81x.nrsuite.core.network

import com.swp81x.nrsuite.core.portal.PortalVisitor

enum class NetworkModeSelection(val wireName: String, val label: String) {
    ACCESS_POINT("ap", "Access Point"),
    STATION("sta", "Station"),
}

data class NetworkProfile(
    val mode: NetworkModeSelection = NetworkModeSelection.ACCESS_POINT,
    val ssid: String = "",
    val password: String = "",
    val channel: Int = 6,
    val hiddenSsid: Boolean = false,
    val autoStart: Boolean = false,
    val apiUrl: String = "",
    val expectedDeviceId: String = "",
    val lastCheckAtMs: Long = 0L,
    val lastSuccessAtMs: Long = 0L,
) {
    val hasUsableApiUrl: Boolean
        get() = apiUrl.startsWith("http://") || apiUrl.startsWith("https://")
}

data class NetworkModeStatus(
    val connectedToUsb: Boolean = false,
    val running: Boolean = false,
    val mode: String = "off",
    val ssid: String = "",
    val channel: Int = 0,
    val ip: String = "",
    val autoStart: Boolean = false,
    val hiddenSsid: Boolean = false,
    val staConnected: Boolean = false,
    val apiConfigured: Boolean = false,
    val apiKeyId: String = "",
    val apiPort: Int = 8080,
    val apiUp: Boolean = false,
    val webModeActive: Boolean = false,
    val apiUrl: String = "",
    val error: String? = null,
)

enum class NetworkApiCheckKind {
    IDLE,
    CHECKING,
    READY,
    UNAUTHORIZED,
    UNREACHABLE,
    INVALID_RESPONSE,
    DEVICE_MISMATCH,
    VERSION_MISMATCH,
    KEY_MISMATCH,
    ERROR,
}

data class NetworkApiCheckResult(
    val kind: NetworkApiCheckKind = NetworkApiCheckKind.IDLE,
    val detail: String = "",
    val deviceId: String = "",
    val apiVersion: Int = 0,
    val keyId: String = "",
    val uptimeMs: Long = 0L,
    val nrsuiteApiDetected: Boolean = false,
)

data class NetworkApiCredential(
    val token: String,
    val keyId: String,
    val deviceId: String,
    val apiUrl: String,
)

/** Runtime snapshot for the Remote API Captive Portal / Evil Twin screens. */
data class RemotePortalStatus(
    val reachable: Boolean = false,
    val running: Boolean = false,
    val transitionPending: Boolean = false,
    val operatorRegistered: Boolean = false,
    val idleKickSeconds: Int = 120,
    val visitorCount: Int = 0,
    val visitorsTotal: Int = 0,
    val visitorsKicked: Int = 0,
    val visitors: List<PortalVisitor> = emptyList(),
    val templateComplete: Boolean = false,
    val templateSize: Int = 0,
    val templateExpected: Int = 0,
    val lastError: String = "",
    val message: String = "",
    val updatedAtMs: Long = 0L,
)

data class RemotePortalEventEntry(
    val id: Long = 0,
    val type: String = "",
    val timestamp: Long = 0,
    val payloadJson: String = "",
    val truncated: Boolean = false,
)

data class RemotePortalSubmissionEntry(
    val id: Long = 0,
    val timestamp: Long = 0,
    val payloadJson: String = "",
    val truncated: Boolean = false,
)

data class RemoteWifiNetwork(
    val ssid: String = "",
    val bssid: String = "",
    val channel: Int = 0,
    val rssi: Int = -127,
    val security: String = "",
)

data class RemoteWifiScanState(
    val scanning: Boolean = false,
    val scanId: Int = 0,
    val total: Int = 0,
    val networks: List<RemoteWifiNetwork> = emptyList(),
    val error: String = "",
    val updatedAtMs: Long = 0L,
)
