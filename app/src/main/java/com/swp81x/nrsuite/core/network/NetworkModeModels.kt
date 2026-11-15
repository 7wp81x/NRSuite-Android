package com.swp81x.nrsuite.core.network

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
