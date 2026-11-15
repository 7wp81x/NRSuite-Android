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
import com.swp81x.nrsuite.core.network.networkApiStopUrl
import com.swp81x.nrsuite.core.network.validateNetworkApiStatusPayload
import com.swp81x.nrsuite.core.session.ConnectionState
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val NETWORK_API_TIMEOUT_MS = 4_000
private const val DEFAULT_AP_PASSWORD = "admin@nrsuite"

private fun defaultNetworkProfileForDevice(deviceId: String, apiUrl: String = ""): NetworkProfile {
    val suffix = deviceId.filter { it.isLetterOrDigit() }
        .takeLast(4)
        .uppercase()
        .ifBlank { "DEV" }
    return NetworkProfile(
        mode = NetworkModeSelection.ACCESS_POINT,
        ssid = "NRSuite-$suffix",
        password = DEFAULT_AP_PASSWORD,
        channel = 6,
        hiddenSsid = false,
        autoStart = false,
        apiUrl = apiUrl,
        expectedDeviceId = deviceId.uppercase(),
    )
}

internal fun MainViewModel.currentNetworkDeviceIdImpl(): String? =
    (connectionState.value as? ConnectionState.Connected)?.deviceId?.takeIf { it.isNotBlank() }

internal fun MainViewModel.ensureNetworkProfileForDeviceImpl(
    deviceId: String,
    apiUrl: String = "",
): NetworkProfile {
    val key = deviceId.trim().uppercase()
    if (key.isBlank()) return NetworkProfile()
    val existing = _networkProfiles.value[key]
    if (existing != null) {
        _activeNetworkDeviceId.value = key
        _networkModeProfile.value = existing
        networkSettingsStore.setSelectedDeviceId(key)
        return existing
    }

    val legacy = networkSettingsStore.loadLegacy()
    val fallback = defaultNetworkProfileForDevice(key, apiUrl)
    val profile = if (legacy != null) {
        legacy.copy(
            ssid = legacy.ssid.ifBlank { fallback.ssid },
            password = legacy.password.ifBlank { DEFAULT_AP_PASSWORD },
            expectedDeviceId = key,
            apiUrl = legacy.apiUrl.ifBlank { apiUrl },
        )
    } else {
        fallback
    }
    _networkProfiles.update { it + (key to profile) }
    _activeNetworkDeviceId.value = key
    _networkModeProfile.value = profile
    networkSettingsStore.save(key, profile)
    networkSettingsStore.setSelectedDeviceId(key)
    if (legacy != null) networkSettingsStore.clearLegacy()
    return profile
}

internal fun MainViewModel.selectNetworkTargetImpl(deviceId: String) {
    val key = deviceId.trim().uppercase()
    val profile = _networkProfiles.value[key] ?: return
    _activeNetworkDeviceId.value = key
    _networkModeProfile.value = profile
    networkSettingsStore.setSelectedDeviceId(key)
    _networkApiCheck.value = NetworkApiCheckResult()
}

internal fun MainViewModel.saveNetworkProfileImpl(profile: NetworkProfile) {
    val deviceId = profile.expectedDeviceId
        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    if (deviceId.isBlank()) {
        _networkModeProfile.value = profile
        return
    }
    val key = deviceId.trim().uppercase()
    val updated = profile.copy(expectedDeviceId = key)
    _networkProfiles.update { it + (key to updated) }
    _activeNetworkDeviceId.value = key
    _networkModeProfile.value = updated
    networkSettingsStore.save(key, updated)
    networkSettingsStore.setSelectedDeviceId(key)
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
    val deviceId = response.optString("device_id", "")
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    val profile = if (deviceId.isNotBlank()) {
        ensureNetworkProfileForDeviceImpl(
            deviceId = deviceId,
            apiUrl = response.optString("network_api_url", ""),
        )
    } else {
        _networkModeProfile.value
    }

    val status = NetworkModeStatus(
        connectedToUsb = connected,
        running = response.optBoolean("network_running", false),
        mode = response.optString("network_mode", "off"),
        ssid = response.optString("network_ssid", ""),
        channel = response.optInt("network_channel", 0),
        ip = response.optString("network_ip", ""),
        autoStart = response.optBoolean("network_auto_start", false),
        hiddenSsid = response.optBoolean("network_hidden", false),
        staConnected = response.optBoolean("network_sta_connected", false),
        apiConfigured = response.optBoolean("network_api_configured", false),
        apiKeyId = response.optString("network_api_key_id", ""),
        apiPort = response.optInt("network_api_port", 8080),
        apiUp = response.optBoolean("network_api_up", false),
        webModeActive = response.optBoolean("web_mode_active", false),
        apiUrl = response.optString("network_api_url", ""),
    )
    _networkModeStatus.value = status
    if (status.apiKeyId.isNotBlank()) _networkApiKeyId.value = status.apiKeyId

    val updated = profile.copy(
        apiUrl = status.apiUrl.ifBlank { profile.apiUrl },
        expectedDeviceId = deviceId.ifBlank { profile.expectedDeviceId },
        autoStart = status.autoStart,
        hiddenSsid = status.hiddenSsid,
    )
    if (updated != profile) saveNetworkProfileImpl(updated)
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

    val cleaned = profile.copy(
        ssid = cleanSsid,
        expectedDeviceId = profile.expectedDeviceId
            .ifBlank { currentNetworkDeviceIdImpl().orEmpty() },
    )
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
                put("hidden", cleaned.hiddenSsid)
                put("auto_start", cleaned.autoStart)
            }
            val response = runCatching {
                activeSession.sendCommand("NETWORK_MODE_START", args, timeoutMs = 15_000)
            }.getOrNull()
            if (response?.optBoolean("ok") == true) {
                applyNetworkModeStatusImpl(response, connected = true)
                appendLog(
                    "Web Mode started: ${cleaned.mode.label} · ${cleaned.ssid}",
                    tag = "network",
                )
                addHistory(
                    "network",
                    "Web Mode started: ${cleaned.mode.label} · ${cleaned.ssid}",
                    HistoryLevel.SUCCESS,
                )
                _toastMessage.value = "Web Mode started."
            } else {
                val error = response?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: response?.optString("msg")?.takeIf { it.isNotBlank() }
                    ?: "timeout"
                _networkModeStatus.value = _networkModeStatus.value.copy(
                    connectedToUsb = true,
                    error = error,
                    running = false,
                    webModeActive = false,
                )
                appendLog("Web Mode start failed: $error", level = LogLevel.ERROR, tag = "network")
                _toastMessage.value = "Web Mode failed: $error"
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
                appendLog("Web Mode stopped; normal USB operation restored.", tag = "network")
                _toastMessage.value = "Web Mode stopped."
            } else {
                _toastMessage.value = "Device did not confirm Web Mode stop."
            }
        } finally {
            _networkModeStopping.value = false
        }
    }
}

internal fun MainViewModel.stopWebModeImpl() {
    if (session != null) {
        stopNetworkModeImpl()
        return
    }
    val profile = _networkModeProfile.value
    val deviceId = profile.expectedDeviceId.ifBlank { _activeNetworkDeviceId.value.orEmpty() }
    val credential = if (deviceId.isBlank()) null else networkApiCredentialStore.load(deviceId)
    if (credential == null) {
        _toastMessage.value = "No saved API key. Connect over USB to stop Web Mode."
        return
    }
    val apiBase = profile.apiUrl.ifBlank { credential.apiUrl }.trim().trimEnd('/')
    if (apiBase.isBlank()) {
        _toastMessage.value = "Enter the API URL before stopping remotely."
        return
    }
    _networkModeStopping.value = true
    scope.launch {
        try {
            val result = networkApiStopRequest(apiBase, credential.token)
            if (result.first) {
                _networkModeStatus.value = _networkModeStatus.value.copy(
                    running = false,
                    mode = "off",
                    apiUp = false,
                    webModeActive = false,
                    error = null,
                )
                _networkApiCheck.value = NetworkApiCheckResult()
                appendLog("Web Mode stopped remotely.", tag = "network")
                _toastMessage.value = "Web Mode stopped remotely."
            } else {
                _toastMessage.value = "Remote stop failed: ${result.second}"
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
    ensureNetworkProfileForDeviceImpl(deviceId)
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
            deviceId = deviceId.uppercase(),
            apiUrl = apiUrl,
        )
        if (!networkApiCredentialStore.save(credential)) {
            _toastMessage.value = "Could not store the API key securely."
            return@launch
        }
        val updatedProfile = _networkModeProfile.value.copy(
            apiUrl = apiUrl,
            expectedDeviceId = deviceId.uppercase(),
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
        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    if (deviceId.isBlank()) return null
    return networkApiCredentialStore.load(deviceId)?.token
}

internal fun MainViewModel.checkNetworkApiImpl() {
    val profile = _networkModeProfile.value
    val deviceId = profile.expectedDeviceId
        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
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

private suspend fun networkApiStopRequest(
    baseUrl: String,
    token: String,
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val stopUrl = networkApiStopUrl(baseUrl)
        ?: return@withContext false to "Invalid API URL."
    val url = runCatching { URL(stopUrl) }.getOrNull()
        ?: return@withContext false to "Invalid API URL."
    var connection: HttpURLConnection? = null
    try {
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = NETWORK_API_TIMEOUT_MS
            readTimeout = NETWORK_API_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Length", "0")
            setRequestProperty("Authorization", "Bearer $token")
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText().take(8 * 1024) }.orEmpty()
        if (code in 200..299) {
            true to body
        } else {
            false to "HTTP $code${body.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""}"
        }
    } catch (_: IOException) {
        false to "Could not reach $baseUrl."
    } catch (error: Throwable) {
        false to (error.message ?: error.javaClass.simpleName)
    } finally {
        connection?.disconnect()
    }
}
