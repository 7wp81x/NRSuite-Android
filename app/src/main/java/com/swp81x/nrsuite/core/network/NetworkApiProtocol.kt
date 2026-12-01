package com.swp81x.nrsuite.core.network

import org.json.JSONObject

const val NETWORK_API_STATUS_PATH = "/api/v1/status"
const val NETWORK_API_STOP_PATH = "/api/v1/network/stop"
const val NETWORK_API_IDENTITY_PATH = "/api/v1/identity"
const val NETWORK_API_VERSION = 1

fun normalizeNetworkApiBaseUrl(baseUrl: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    // v2 remote mode shares the captive-portal HTTP listener on port 80.
    // Migrate legacy stored URLs from the old dedicated 8080 API listener.
    return trimmed.replace(
        Regex("^(https?://[^/:]+):8080$", RegexOption.IGNORE_CASE),
        "$1",
    )
}

fun networkApiStatusUrl(baseUrl: String): String? {
    val base = normalizeNetworkApiBaseUrl(baseUrl)
    if (base.isBlank()) return null
    if (!base.startsWith("http://") && !base.startsWith("https://")) return null
    return base + NETWORK_API_STATUS_PATH
}

fun networkApiIdentityUrl(baseUrl: String): String? {
    val base = normalizeNetworkApiBaseUrl(baseUrl)
    if (base.isBlank()) return null
    if (!base.startsWith("http://") && !base.startsWith("https://")) return null
    return base + NETWORK_API_IDENTITY_PATH
}

fun networkApiStopUrl(baseUrl: String): String? {
    val base = normalizeNetworkApiBaseUrl(baseUrl)
    if (base.isBlank()) return null
    if (!base.startsWith("http://") && !base.startsWith("https://")) return null
    return base + NETWORK_API_STOP_PATH
}

fun networkApiRebootUrl(baseUrl: String): String? {
    val base = normalizeNetworkApiBaseUrl(baseUrl)
    if (base.isBlank()) return null
    if (!base.startsWith("http://") && !base.startsWith("https://")) return null
    return base + "/api/v1/device/reboot"
}

fun validateNetworkApiStatusPayload(
    json: JSONObject,
    expectedDeviceId: String,
    expectedKeyId: String,
): NetworkApiCheckResult {
    if (!json.optBoolean("ok", false)) {
        return NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = json.optString("error", "Device reported an API error."),
        )
    }
    val apiVersion = json.optInt("api_version", 0)
    if (apiVersion != NETWORK_API_VERSION) {
        return NetworkApiCheckResult(
            kind = NetworkApiCheckKind.VERSION_MISMATCH,
            detail = "Unsupported API version $apiVersion.",
            apiVersion = apiVersion,
        )
    }
    val returnedDeviceId = json.optString("device_id", "")
    if (expectedDeviceId.isNotBlank() &&
        returnedDeviceId.isNotBlank() &&
        !returnedDeviceId.equals(expectedDeviceId, ignoreCase = true)
    ) {
        return NetworkApiCheckResult(
            kind = NetworkApiCheckKind.DEVICE_MISMATCH,
            detail = "Expected $expectedDeviceId but reached $returnedDeviceId.",
            deviceId = returnedDeviceId,
            apiVersion = apiVersion,
        )
    }
    val returnedKeyId = json.optString("network_api_key_id", "")
    if (expectedKeyId.isNotBlank() &&
        returnedKeyId.isNotBlank() &&
        !returnedKeyId.equals(expectedKeyId, ignoreCase = true)
    ) {
        return NetworkApiCheckResult(
            kind = NetworkApiCheckKind.KEY_MISMATCH,
            detail = "The device API key has changed. Rotate/pair it again over USB.",
            deviceId = returnedDeviceId,
            apiVersion = apiVersion,
            keyId = returnedKeyId,
        )
    }
    return NetworkApiCheckResult(
        kind = NetworkApiCheckKind.READY,
        detail = "Authenticated API ready.",
        deviceId = returnedDeviceId,
        apiVersion = apiVersion,
        keyId = returnedKeyId,
    )
}
