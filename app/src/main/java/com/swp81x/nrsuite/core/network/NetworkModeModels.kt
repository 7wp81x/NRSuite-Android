package com.swp81x.nrsuite.core.network

import com.swp81x.nrsuite.core.portal.PortalVisitor
import com.swp81x.nrsuite.core.wpa.CapturedPmkid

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
    val apiPort: Int = 80,
    val apiUp: Boolean = false,
    val webModeActive: Boolean = false,
    val apiUrl: String = "",
    val heapBytes: Int = 0,
    val heapMinFreeBytes: Int = 0,
    val heapMaxAllocBytes: Int = 0,
    val uptimeMs: Long = 0L,
    val resetReason: String = "",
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
    val heapBytes: Int = 0,
    val heapMinFreeBytes: Int = 0,
    val heapMaxAllocBytes: Int = 0,
    val nrsuiteApiDetected: Boolean = false,
    val features: Set<String> = emptySet(),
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
    val mode: String = "",
    val sessionId: Long = 0L,
    val apiEventsLastId: Long = 0L,
    val apiSubmissionsLastId: Long = 0L,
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
    val handshakeAttached: Boolean = false,
    val handshakeId: String = "",
    val message: String = "",
    val captureActive: Boolean = false,
    val handshakeReady: Boolean = false,
    val beaconIncluded: Boolean = false,
    val captureSessionId: Long = 0L,
    val captureFramesSeen: Int = 0,
    val captureDropped: Int = 0,
    val handshakeFileSize: Int = 0,
    val handshakeBssid: String = "",
    val handshakeStation: String = "",
    val handshakeSsid: String = "",
    val captureError: String = "",
    val heapBytes: Int = 0,
    val heapMinFreeBytes: Int = 0,
    val heapMaxAllocBytes: Int = 0,
    val uptimeMs: Long = 0L,
    val resetReason: String = "",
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
    val vendor: String = "",
    val wps: Boolean = false,
)

data class RemoteWifiScanState(
    val scanning: Boolean = false,
    val scanId: Int = 0,
    val total: Int = 0,
    val networks: List<RemoteWifiNetwork> = emptyList(),
    val error: String = "",
    val updatedAtMs: Long = 0L,
)


/** Remote capture-only handshake session state. */
data class RemoteHandshakeCaptureStatus(
    val reachable: Boolean = false,
    val captureActive: Boolean = false,
    val handshakeReady: Boolean = false,
    val m1Seen: Boolean = false,
    val m2Seen: Boolean = false,
    val m3Seen: Boolean = false,
    val m4Seen: Boolean = false,
    val pmkidMode: Boolean = false,
    val pmkidReady: Boolean = false,
    val pmkidValid: Boolean = false,
    val pmkidAllZero: Boolean = false,
    val pmkidHex: String = "",
    val sessionId: Long = 0L,
    val handshakeId: String = "",
    val ssid: String = "",
    val bssid: String = "",
    val station: String = "",
    val framesSeen: Int = 0,
    val dropped: Int = 0,
    val fileSize: Int = 0,
    val error: String = "",
    val captureLastError: String = "",
    val channel: Int = 6,
    val timeoutMs: Int = 30000,
    val deauth: Boolean = false,
    val startedAtMs: Long = 0L,
    val remainingMs: Long = 0L,
    val message: String = "",
    val heapBytes: Int = 0,
    val heapMinFreeBytes: Int = 0,
    val heapMaxAllocBytes: Int = 0,
    val uptimeMs: Long = 0L,
    val resetReason: String = "",
    val updatedAtMs: Long = 0L,
)

data class RemoteHandshakeArtifact(
    val handshakeId: String,
    val ssid: String,
    val bssid: String,
    val station: String,
    val fileSize: Int,
    val localPath: String,
    val capturedAtMs: Long,
    val valid: Boolean = true,
    val validationMessage: String = "",
    val pmkid: CapturedPmkid? = null,
)
