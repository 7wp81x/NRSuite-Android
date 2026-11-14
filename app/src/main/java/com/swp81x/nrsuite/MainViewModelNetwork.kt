package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.NetworkApiCheckResult
import com.swp81x.nrsuite.core.network.NetworkApiCredential
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.core.network.NetworkModeStatus
import com.swp81x.nrsuite.core.network.NetworkProfile
import com.swp81x.nrsuite.core.network.networkApiStatusUrl
import com.swp81x.nrsuite.core.network.validateNetworkApiStatusPayload
import com.swp81x.nrsuite.core.session.ConnectionState
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val NETWORK_API_TIMEOUT_MS = 4_000

internal fun MainViewModel.currentNetworkDeviceIdImpl(): String? =
    (connectionState.value as? ConnectionState.Connected)?.deviceId?.takeIf { it.isNotBlank() }

internal fun MainViewModel.saveNetworkProfileImpl(profile: NetworkProfile) {
    _networkModeProfile.value = profile
    networkSettingsStore.save(profile)
}

internal fun MainViewModel.refreshNetworkModeStatusImpl() {
    val activeSession = session
    if (activeSession == null) {
        _networkModeStatus.value = _networkModeStatus.value.copy(connectedToUsb = false)
        return
    }
    scope.launch {
        val response = runCatching {
            activeSession.sendCommand("NETWORK_MODE_STATUS", timeoutMs = 5_000)
        }.getOrNull()
        if (response?.optBoolean("ok") == true) {
            applyNetworkModeStatusImpl(response, connected = true)
        } else {
            _networkModeStatus.value = _networkModeStatus.value.copy(
                connectedToUsb = true,
                error = response?.optString("msg")?.takeIf { it.isNotBlank() }
                    ?: "Could not read network mode status.",
            )
        }
    }
}

private fun MainViewModel.applyNetworkModeStatusImpl(
    response: JSONObject,
    connected: Boolean,
) {
    val status = NetworkModeStatus(
        connectedToUsb = connected,
        running = response.optBoolean("network_running", false),
        mode = response.optString("network_mode", "off"),
        ssid = response.optString("network_ssid", ""),
        channel = response.optInt("network_channel", 0),
        ip = response.optString("network_ip", ""),
        autoStart = response.optBoolean("network_auto_start", false),
        staConnected = response.optBoolean("network_sta_connected", false),
        apiConfigured = response.optBoolean("network_api_configured", false),
        apiKeyId = response.optString("network_api_key_id", ""),
        apiPort = response.optInt("network_api_port", 8080),
        apiUp = response.optBoolean("network_api_up", false),
        apiUrl = response.optString("network_api_url", ""),
    )
    _networkModeStatus.value = status
    if (status.apiKeyId.isNotBlank()) _networkApiKeyId.value = status.apiKeyId

    val deviceId = response.optString("device_id", "")
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    val currentProfile = _networkModeProfile.value
    if (deviceId.isNotBlank() || status.apiUrl.isNotBlank()) {
        val updated = currentProfile.copy(
            apiUrl = status.apiUrl.ifBlank { currentProfile.apiUrl },
            expectedDeviceId = deviceId.ifBlank { currentProfile.expectedDeviceId },
            autoStart = status.autoStart,
        )
        if (updated != currentProfile) {
            _networkModeProfile.value = updated
            networkSettingsStore.save(updated)
        }
    }
}

internal fun MainViewModel.startNetworkModeImpl(profile: NetworkProfile) {
    if (_networkModeStarting.value || _networkModeStopping.value) return
    val activeSession = session
    if (activeSession == null) {
        _toastMessage.value = "Connect an NRSuite device over USB first."
        return
    }

    val cleanSsid = profile.ssid.trim()
    if (cleanSsid.isBlank() || cleanSsid.length > 32) {
        _toastMessage.value = "Enter a valid SSID (1-32 characters)."
        return
    }
    if (profile.mode == NetworkModeSelection.ACCESS_POINT &&
        profile.password.isNotEmpty() &&
        profile.password.length !in 8..63
    ) {
        _toastMessage.value = "AP password must be empty or 8-63 characters."
        return
    }
    if (profile.mode == NetworkModeSelection.ACCESS_POINT && profile.channel !in 1..14) {
        _toastMessage.value = "AP channel must be between 1 and 14."
        return
    }

    val cleaned = profile.copy(ssid = cleanSsid)
    saveNetworkProfileImpl(cleaned)
    _networkModeStarting.value = true
    _networkApiCheck.value = NetworkApiCheckResult()
    scope.launch {
        try {
            val args = JSONObject().apply {
                put("mode", cleaned.mode.wireName)
                put("ssid", cleaned.ssid)
                put("password", cleaned.password)
                put("channel", cleaned.channel)
                put("auto_start", cleaned.autoStart)
            }
            val response = runCatching {
                activeSession.sendCommand("NETWORK_MODE_START", args, timeoutMs = 15_000)
            }.getOrNull()
            if (response?.optBoolean("ok") == true) {
                applyNetworkModeStatusImpl(response, connected = true)
                appendLog(
                    "Network mode started: ${cleaned.mode.label} · ${cleaned.ssid}",
                    tag = "network",
                )
                addHistory(
                    "network",
                    "Network mode started: ${cleaned.mode.label} · ${cleaned.ssid}",
                    HistoryLevel.SUCCESS,
                )
                _toastMessage.value = "Network mode started."
            } else {
                val error = response?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: response?.optString("msg")?.takeIf { it.isNotBlank() }
                    ?: "timeout"
                _networkModeStatus.value = _networkModeStatus.value.copy(
                    connectedToUsb = true,
                    error = error,
                    running = false,
                )
                appendLog("Network mode start failed: $error", level = LogLevel.ERROR, tag = "network")
                _toastMessage.value = "Network mode failed: $error"
            }
        } finally {
            _networkModeStarting.value = false
        }
    }
}

internal fun MainViewModel.stopNetworkModeImpl() {
    if (_networkModeStopping.value) return
    val activeSession = session
    if (activeSession == null) {
        _toastMessage.value = "Connect an NRSuite device over USB first."
        return
    }
    _networkModeStopping.value = true
    scope.launch {
        try {
            val response = runCatching {
                activeSession.sendCommand("NETWORK_MODE_STOP", timeoutMs = 10_000)
            }.getOrNull()
            if (response?.optBoolean("ok") == true) {
                applyNetworkModeStatusImpl(response, connected = true)
                _networkApiCheck.value = NetworkApiCheckResult()
                appendLog("Network mode stopped.", tag = "network")
                _toastMessage.value = "Network mode stopped."
            } else {
                _toastMessage.value = "Device did not confirm network mode stop."
            }
        } finally {
            _networkModeStopping.value = false
        }
    }
}

internal fun MainViewModel.rotateNetworkApiKeyImpl() {
    val activeSession = session
    if (activeSession == null) {
        _toastMessage.value = "Connect the device over USB to rotate the API key."
        return
    }
    val deviceId = currentNetworkDeviceIdImpl()
    if (deviceId.isNullOrBlank()) {
        _toastMessage.value = "Device ID is unavailable; reconnect over USB and retry."
        return
    }
    scope.launch {
        val response = runCatching {
            activeSession.sendCommand("NETWORK_API_KEY_ROTATE", timeoutMs = 8_000)
        }.getOrNull()
        if (response?.optBoolean("ok") != true) {
            val error = response?.optString("error")?.takeIf { it.isNotBlank() } ?: "timeout"
            appendLog("API key rotation failed: $error", level = LogLevel.ERROR, tag = "network")
            _toastMessage.value = "API key rotation failed: $error"
            return@launch
        }

        val token = response.optString("api_key", "")
        val keyId = response.optString("key_id", "")
        if (token.isBlank() || keyId.isBlank()) {
            _toastMessage.value = "Device returned an incomplete API key response."
            return@launch
        }
        val apiUrl = response.optString("network_api_url", "")
            .ifBlank { _networkModeProfile.value.apiUrl }
        val credential = NetworkApiCredential(
            token = token,
            keyId = keyId,
            deviceId = deviceId,
            apiUrl = apiUrl,
        )
        if (!networkApiCredentialStore.save(credential)) {
            _toastMessage.value = "Could not store the API key securely."
            return@launch
        }
        val updatedProfile = _networkModeProfile.value.copy(
            apiUrl = apiUrl,
            expectedDeviceId = deviceId,
        )
        saveNetworkProfileImpl(updatedProfile)
        _networkApiKeyId.value = keyId
        applyNetworkModeStatusImpl(response, connected = true)
        appendLog("Generated persistent API key $keyId for $deviceId.", tag = "network")
        _toastMessage.value = "API key generated and stored."
    }
}

internal fun MainViewModel.clearNetworkApiKeyImpl() {
    val activeSession = session
    if (activeSession == null) {
        _toastMessage.value = "Connect the device over USB to clear the API key."
        return
    }
    val deviceId = currentNetworkDeviceIdImpl()
    scope.launch {
        val response = runCatching {
            activeSession.sendCommand("NETWORK_API_KEY_CLEAR", timeoutMs = 8_000)
        }.getOrNull()
        if (response?.optBoolean("ok") == true) {
            if (!deviceId.isNullOrBlank()) networkApiCredentialStore.remove(deviceId)
            _networkApiKeyId.value = ""
            _networkApiCheck.value = NetworkApiCheckResult()
            applyNetworkModeStatusImpl(response, connected = true)
            appendLog("Persistent API key cleared.", tag = "network")
            _toastMessage.value = "API key cleared."
        } else {
            _toastMessage.value = "Could not clear the API key."
        }
    }
}

internal fun MainViewModel.networkApiTokenImpl(): String? {
    val deviceId = _networkModeProfile.value.expectedDeviceId
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    if (deviceId.isBlank()) return null
    return networkApiCredentialStore.load(deviceId)?.token
}

internal fun MainViewModel.checkNetworkApiImpl() {
    val profile = _networkModeProfile.value
    val deviceId = profile.expectedDeviceId.ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    if (deviceId.isBlank()) {
        _networkApiCheck.value = NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = "No paired device identity is stored. Connect over USB and generate an API key first.",
        )
        return
    }
    val credential = networkApiCredentialStore.load(deviceId)
    if (credential == null) {
        _networkApiCheck.value = NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = "No saved API key. Connect over USB and rotate the API key.",
        )
        return
    }
    val apiBase = profile.apiUrl.ifBlank { credential.apiUrl }.trim().trimEnd('/')
    if (apiBase.isBlank()) {
        _networkApiCheck.value = NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = "Enter the API base URL shown by the device.",
        )
        return
    }
    _networkApiCheck.value = NetworkApiCheckResult(kind = NetworkApiCheckKind.CHECKING)
    scope.launch {
        val result = networkApiCheckRequest(
            baseUrl = apiBase,
            token = credential.token,
            expectedDeviceId = credential.deviceId,
            expectedKeyId = credential.keyId,
        )
        _networkApiCheck.value = result
        if (result.kind == NetworkApiCheckKind.READY) {
            appendLog("Remote API verified for ${result.deviceId}.", tag = "network")
        } else {
            appendLog(
                "Remote API check failed: ${result.kind} · ${result.detail}",
                level = LogLevel.ERROR,
                tag = "network",
            )
        }
    }
}

private suspend fun networkApiCheckRequest(
    baseUrl: String,
    token: String,
    expectedDeviceId: String,
    expectedKeyId: String,
): NetworkApiCheckResult = withContext(Dispatchers.IO) {
    val statusUrl = networkApiStatusUrl(baseUrl)
        ?: return@withContext NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = "Invalid API URL. Use an http:// or https:// base URL.",
        )
    val url = runCatching { URL(statusUrl) }.getOrNull()
        ?: return@withContext NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = "Invalid API URL.",
        )

    var connection: HttpURLConnection? = null
    try {
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = NETWORK_API_TIMEOUT_MS
            readTimeout = NETWORK_API_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText().take(16 * 1024) }.orEmpty()
        if (code == 401) {
            return@withContext NetworkApiCheckResult(
                kind = NetworkApiCheckKind.UNAUTHORIZED,
                detail = "The device rejected the saved API key.",
            )
        }
        if (code !in 200..299) {
            return@withContext NetworkApiCheckResult(
                kind = NetworkApiCheckKind.ERROR,
                detail = "HTTP $code${body.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""}",
            )
        }
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return@withContext NetworkApiCheckResult(
                kind = NetworkApiCheckKind.INVALID_RESPONSE,
                detail = "The endpoint did not return JSON.",
            )
        validateNetworkApiStatusPayload(
            json = json,
            expectedDeviceId = expectedDeviceId,
            expectedKeyId = expectedKeyId,
        )
    } catch (_: IOException) {
        NetworkApiCheckResult(
            kind = NetworkApiCheckKind.UNREACHABLE,
            detail = "Could not reach $baseUrl. Join the device AP or the same LAN, then retry.",
        )
    } catch (error: Throwable) {
        NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = error.message ?: error.javaClass.simpleName,
        )
    } finally {
        connection?.disconnect()
    }
}
