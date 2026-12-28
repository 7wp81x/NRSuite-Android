package com.swp81x.nrsuite

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.NetworkApiCheckResult
import com.swp81x.nrsuite.core.network.NetworkApiCredential
import com.swp81x.nrsuite.core.network.NetworkModeSelection
import com.swp81x.nrsuite.core.network.RemoteManagementApConnectivity
import com.swp81x.nrsuite.core.network.ipv4Slash24Prefix
import com.swp81x.nrsuite.core.network.managementSubnetPrefix
import com.swp81x.nrsuite.core.network.NetworkModeStatus
import com.swp81x.nrsuite.core.network.NetworkProfile
import com.swp81x.nrsuite.core.network.networkApiIdentityUrl
import com.swp81x.nrsuite.core.network.networkApiRebootUrl
import com.swp81x.nrsuite.core.network.networkApiStatusUrl
import com.swp81x.nrsuite.core.network.normalizeNetworkApiBaseUrl
import com.swp81x.nrsuite.core.network.networkApiStopUrl
import com.swp81x.nrsuite.core.network.validateNetworkApiStatusPayload
import com.swp81x.nrsuite.core.session.ConnectionState
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val NETWORK_API_TIMEOUT_MS = 4_000
private const val NETWORK_API_FAST_TIMEOUT_MS = 2_000
private const val DEFAULT_AP_PASSWORD = "admin@nrsuite"
internal const val DEFAULT_REMOTE_API_URL = "http://192.168.4.1"

private fun NetworkProfile.withDefaultRemoteApiUrl(): NetworkProfile {
    if (mode == NetworkModeSelection.ACCESS_POINT && apiUrl.isBlank()) {
        return copy(apiUrl = DEFAULT_REMOTE_API_URL)
    }
    return this
}

private fun defaultNetworkProfileForDevice(
    deviceId: String,
    mode: NetworkModeSelection,
    apiUrl: String = "",
): NetworkProfile {
    val suffix = deviceId.filter { it.isLetterOrDigit() }
        .takeLast(4)
        .uppercase()
        .ifBlank { "DEV" }
    return NetworkProfile(
        mode = mode,
        ssid = if (mode == NetworkModeSelection.ACCESS_POINT) "NRSuite-$suffix" else "",
        password = if (mode == NetworkModeSelection.ACCESS_POINT) DEFAULT_AP_PASSWORD else "",
        channel = 6,
        hiddenSsid = false,
        autoStart = true,
        apiUrl = apiUrl.ifBlank {
            if (mode == NetworkModeSelection.ACCESS_POINT) DEFAULT_REMOTE_API_URL else ""
        },
        expectedDeviceId = deviceId.uppercase(),
    )
}

internal fun MainViewModel.currentNetworkDeviceIdImpl(): String? =
    (connectionState.value as? ConnectionState.Connected)?.deviceId?.takeIf { it.isNotBlank() }

internal fun MainViewModel.ensureNetworkProfileForDeviceImpl(
    deviceId: String,
    mode: NetworkModeSelection = _selectedNetworkMode.value,
    apiUrl: String = "",
): NetworkProfile {
    val key = deviceId.trim().uppercase()
    if (key.isBlank()) return NetworkProfile(mode = mode)
    _selectedNetworkMode.value = mode
    val stored = networkSettingsStore.load(key, mode)
    if (stored != null) {
        val existing = stored.withDefaultRemoteApiUrl()
        if (existing != stored) networkSettingsStore.save(key, existing)
        if (mode == NetworkModeSelection.ACCESS_POINT) {
            _networkProfiles.update { it + (key to existing) }
        }
        _activeNetworkDeviceId.value = key
        _networkModeProfile.value = existing
        networkSettingsStore.setSelectedDeviceId(key)
        return existing
    }

    val legacy = if (mode == NetworkModeSelection.ACCESS_POINT) {
        networkSettingsStore.loadLegacy()
    } else {
        null
    }
    val fallback = defaultNetworkProfileForDevice(key, mode, apiUrl)
    val profile = if (legacy != null) {
        legacy.copy(
            mode = mode,
            ssid = legacy.ssid.ifBlank { fallback.ssid },
            password = legacy.password.ifBlank { fallback.password },
            expectedDeviceId = key,
            apiUrl = legacy.apiUrl.ifBlank { fallback.apiUrl },
        ).withDefaultRemoteApiUrl()
    } else {
        fallback.withDefaultRemoteApiUrl()
    }
    if (mode == NetworkModeSelection.ACCESS_POINT) {
        _networkProfiles.update { it + (key to profile) }
    }
    _activeNetworkDeviceId.value = key
    _networkModeProfile.value = profile
    networkSettingsStore.save(key, profile)
    networkSettingsStore.setSelectedDeviceId(key)
    if (legacy != null) networkSettingsStore.clearLegacy()
    refreshNetworkApiKeyPresenceImpl()
    return profile
}

internal fun MainViewModel.selectNetworkModeImpl(mode: NetworkModeSelection) {
    _selectedNetworkMode.value = mode
    _networkApiCheck.value = NetworkApiCheckResult()
    val deviceId = currentNetworkDeviceIdImpl()
        ?: _activeNetworkDeviceId.value
        ?: return
    ensureNetworkProfileForDeviceImpl(deviceId, mode)
}

internal fun MainViewModel.selectNetworkTargetImpl(deviceId: String) {
    val key = deviceId.trim().uppercase()
    val profile = _networkProfiles.value[key] ?: return
    _activeNetworkDeviceId.value = key
    _networkModeProfile.value = profile
    _selectedNetworkMode.value = profile.mode
    networkSettingsStore.setSelectedDeviceId(key)
    _networkApiCheck.value = NetworkApiCheckResult()
    refreshNetworkApiKeyPresenceImpl()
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
    val updated = profile.copy(expectedDeviceId = key).withDefaultRemoteApiUrl()
    if (updated.mode == NetworkModeSelection.ACCESS_POINT) {
        _networkProfiles.update { it + (key to updated) }
    }
    _selectedNetworkMode.value = updated.mode
    _activeNetworkDeviceId.value = key
    _networkModeProfile.value = updated
    networkSettingsStore.save(key, updated)
    networkSettingsStore.setSelectedDeviceId(key)
    refreshNetworkApiKeyPresenceImpl()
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
    val reportedMode = response.optString("network_mode", "")
    val mode = when (reportedMode) {
        "ap" -> NetworkModeSelection.ACCESS_POINT
        "sta" -> NetworkModeSelection.STATION
        else -> _selectedNetworkMode.value
    }
    val profile = if (deviceId.isNotBlank()) {
        ensureNetworkProfileForDeviceImpl(
            deviceId = deviceId,
            mode = mode,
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
        apiPort = response.optInt("network_api_port", 80),
        apiUp = response.optBoolean("network_api_up", false),
        webModeActive = response.optBoolean("web_mode_active", false),
        apiUrl = response.optString("network_api_url", ""),
        heapBytes = response.optInt("heap", 0),
        heapMinFreeBytes = response.optInt("heap_min_free", 0),
        heapMaxAllocBytes = response.optInt("heap_max_alloc", 0),
        uptimeMs = response.optLong("uptime", 0L),
        resetReason = response.optString("reset_reason", ""),
    )
    _networkModeStatus.value = status
    if (status.apiKeyId.isNotBlank()) _networkApiKeyId.value = status.apiKeyId

    // Never let periodic USB status polling overwrite the API URL the user is
    // editing. Only fill it when this device/profile has no URL yet.
    val updated = profile.copy(
        apiUrl = profile.apiUrl.ifBlank { status.apiUrl },
        expectedDeviceId = deviceId.ifBlank { profile.expectedDeviceId },
        autoStart = status.autoStart,
        hiddenSsid = status.hiddenSsid,
    )
    if (updated != profile) saveNetworkProfileImpl(updated)
    refreshNetworkApiKeyPresenceImpl()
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
        autoStart = true,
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
                put("auto_start", true)
            }
            val response = runCatching {
                activeSession.sendCommand("NETWORK_MODE_START", args, timeoutMs = 15_000)
            }.getOrNull()
            if (response?.optBoolean("ok") == true) {
                applyNetworkModeStatusImpl(response, connected = true)
                val deviceId = response.optString("device_id", "")
                    .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
                if (cleaned.mode == NetworkModeSelection.ACCESS_POINT) {
                    val keyReady = ensureApiKeyAfterStart(
                        session = activeSession,
                        deviceId = deviceId,
                        apiUrl = response.optString("network_api_url", ""),
                        firmwareConfigured = response.optBoolean("network_api_configured", false),
                    )
                    if (!keyReady) {
                        appendLog(
                            "Remote Mode started, but the persistent API key could not be prepared.",
                            level = LogLevel.ERROR,
                            tag = "network",
                        )
                    }
                } else {
                    _networkApiCheck.value = NetworkApiCheckResult()
                }
                appendLog(
                    "${if (cleaned.mode == NetworkModeSelection.ACCESS_POINT) "Remote Mode" else "Client Mode"} started: ${cleaned.ssid}",
                    tag = "network",
                )
                addHistory(
                    "network",
                    "${if (cleaned.mode == NetworkModeSelection.ACCESS_POINT) "Remote Mode" else "Client Mode"} started: ${cleaned.ssid}",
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

internal fun MainViewModel.rebootRemoteDeviceImpl() {
    if (_remoteDeviceRebooting.value) return
    val profile = _networkModeProfile.value
    val deviceId = profile.expectedDeviceId.ifBlank { _activeNetworkDeviceId.value.orEmpty() }
    val credential = if (deviceId.isBlank()) null else networkApiCredentialStore.load(deviceId)
    if (credential == null) {
        _toastMessage.value = "Remote API is not paired. Connect over USB and verify the API key."
        return
    }
    val apiBase = normalizeNetworkApiBaseUrl(profile.apiUrl.ifBlank { credential.apiUrl })
    if (apiBase.isBlank()) {
        _toastMessage.value = "Enter the API URL before rebooting the device."
        return
    }
    _remoteDeviceRebooting.value = true
    scope.launch {
        try {
            val (accepted, detail) = networkApiRebootRequest(apiBase, credential.token)
            if (!accepted) {
                _toastMessage.value = "Remote reboot failed: $detail"
                appendLog("Remote reboot failed: $detail", level = LogLevel.ERROR, tag = "network")
                return@launch
            }
            _networkApiCheck.value = NetworkApiCheckResult(
                kind = NetworkApiCheckKind.CHECKING,
                detail = "Device rebooting; waiting for the management AP and Remote API…",
            )
            _toastMessage.value = "Device rebooting; waiting for it to return."
            appendLog("Remote reboot accepted; waiting for reconnect.", tag = "network")
            delay(4_000)
            repeat(30) {
                val result = networkApiCheckRequest(
                    baseUrl = apiBase,
                    token = credential.token,
                    expectedDeviceId = credential.deviceId,
                    expectedKeyId = credential.keyId,
                )
                if (result.kind == NetworkApiCheckKind.READY) {
                    _networkApiCheck.value = result
                    _networkModeStatus.update {
                        it.copy(
                            running = true,
                            mode = "ap",
                            apiUp = true,
                            webModeActive = true,
                            error = null,
                        )
                    }
                    _toastMessage.value = "Device reconnected."
                    appendLog("Remote device reconnected after reboot.", tag = "network")
                    return@launch
                }
                delay(2_000)
            }
            _networkApiCheck.value = NetworkApiCheckResult(
                kind = NetworkApiCheckKind.UNREACHABLE,
                detail = "Device did not return. Join the management AP and tap Refresh.",
            )
            _toastMessage.value = "Device did not return; reconnect to the management AP and refresh."
        } finally {
            _remoteDeviceRebooting.value = false
        }
    }
}

internal fun MainViewModel.stopRemoteWebModeImpl() {
    val profile = _networkModeProfile.value
    val deviceId = profile.expectedDeviceId.ifBlank { _activeNetworkDeviceId.value.orEmpty() }
    val credential = if (deviceId.isBlank()) null else networkApiCredentialStore.load(deviceId)
    if (credential == null) {
        _toastMessage.value = "No saved API key. Connect over USB to stop Web Mode."
        return
    }
    val apiBase = normalizeNetworkApiBaseUrl(profile.apiUrl.ifBlank { credential.apiUrl })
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

private suspend fun MainViewModel.ensureApiKeyAfterStart(
    session: com.swp81x.nrsuite.core.session.NrSession,
    deviceId: String,
    apiUrl: String,
    firmwareConfigured: Boolean,
): Boolean {
    if (deviceId.isBlank()) return false
    val key = deviceId.uppercase()
    val effectiveUrl = apiUrl.trim().trimEnd('/')
    val existing = networkApiCredentialStore.load(key)
    if (existing != null && firmwareConfigured) {
        val baseUrl = effectiveUrl.ifBlank { existing.apiUrl }.trim().trimEnd('/')
        if (baseUrl.isNotBlank()) {
            val check = networkApiCheckRequest(
                baseUrl = baseUrl,
                token = existing.token,
                expectedDeviceId = existing.deviceId,
                expectedKeyId = existing.keyId,
                timeoutMs = NETWORK_API_FAST_TIMEOUT_MS,
            )
            when (check.kind) {
                NetworkApiCheckKind.READY -> {
                    val profile = ensureNetworkProfileForDeviceImpl(
                        key,
                        NetworkModeSelection.ACCESS_POINT,
                        baseUrl,
                    )
                    if (profile.apiUrl != baseUrl) {
                        saveNetworkProfileImpl(profile.copy(apiUrl = baseUrl))
                    }
                    return true
                }
                NetworkApiCheckKind.UNAUTHORIZED,
                NetworkApiCheckKind.KEY_MISMATCH,
                NetworkApiCheckKind.DEVICE_MISMATCH -> {
                    // Rotate below: the firmware says it has a key, but the
                    // stored token no longer authenticates. This happens after
                    // reflashing or switching between paired devices.
                }
                NetworkApiCheckKind.UNREACHABLE,
                NetworkApiCheckKind.INVALID_RESPONSE,
                NetworkApiCheckKind.CHECKING,
                NetworkApiCheckKind.IDLE,
                NetworkApiCheckKind.ERROR,
                NetworkApiCheckKind.VERSION_MISMATCH -> {
                    // The management AP may not be reachable yet during the
                    // USB->Wi-Fi transition. Keep the existing credential and
                    // let the post-join auto-check repair it if it is stale.
                    val profile = ensureNetworkProfileForDeviceImpl(
                        key,
                        NetworkModeSelection.ACCESS_POINT,
                        baseUrl,
                    )
                    if (profile.apiUrl != baseUrl) {
                        saveNetworkProfileImpl(profile.copy(apiUrl = baseUrl))
                    }
                    return true
                }
            }
        }
    }

    val response = runCatching {
        session.sendCommand("NETWORK_API_KEY_ROTATE", timeoutMs = 8_000)
    }.getOrNull() ?: return false
    if (!response.optBoolean("ok")) return false
    val token = response.optString("api_key", "")
    val keyId = response.optString("key_id", "")
    if (token.isBlank() || keyId.isBlank()) return false
    val rotatedUrl = response.optString("network_api_url", "").ifBlank { apiUrl }
        .trim()
        .trimEnd('/')
    if (!networkApiCredentialStore.save(
            NetworkApiCredential(
                token = token,
                keyId = keyId,
                deviceId = key,
                apiUrl = rotatedUrl,
            ),
        )
    ) {
        return false
    }
    val profile = ensureNetworkProfileForDeviceImpl(key, NetworkModeSelection.ACCESS_POINT, rotatedUrl)
    saveNetworkProfileImpl(profile.copy(apiUrl = rotatedUrl, expectedDeviceId = key))
    _networkApiKeyId.value = keyId
    applyNetworkModeStatusImpl(response, connected = true)
    refreshNetworkApiKeyPresenceImpl()
    return true
}

private suspend fun MainViewModel.repairRemoteApiCredentialIfNeeded(
    deviceId: String,
    profile: NetworkProfile,
): NetworkApiCheckResult? {
    val key = deviceId.trim().uppercase()
    if (key.isBlank()) return null
    val activeSession = session ?: return null
    val attachedDeviceId = currentNetworkDeviceIdImpl() ?: return null
    if (!attachedDeviceId.equals(key, ignoreCase = true)) return null
    if (!_networkModeStatus.value.running) return null

    val response = runCatching {
        activeSession.sendCommand("NETWORK_API_KEY_ROTATE", timeoutMs = 8_000)
    }.getOrNull() ?: return null
    if (!response.optBoolean("ok", false)) return null
    val token = response.optString("api_key", "")
    val keyId = response.optString("key_id", "")
    val apiUrl = response.optString("network_api_url", "")
        .ifBlank { profile.apiUrl }
        .trim()
        .trimEnd('/')
    if (token.isBlank() || keyId.isBlank() || apiUrl.isBlank()) return null
    if (!networkApiCredentialStore.save(
            NetworkApiCredential(
                token = token,
                keyId = keyId,
                deviceId = key,
                apiUrl = apiUrl,
            ),
        )
    ) {
        return null
    }
    val refreshedProfile = ensureNetworkProfileForDeviceImpl(
        key,
        NetworkModeSelection.ACCESS_POINT,
        apiUrl,
    ).copy(apiUrl = apiUrl, expectedDeviceId = key)
    saveNetworkProfileImpl(refreshedProfile)
    _networkApiKeyId.value = keyId
    applyNetworkModeStatusImpl(response, connected = true)
    refreshNetworkApiKeyPresenceImpl()
    appendLog("Re-paired Remote API key $keyId for $key after an authentication mismatch.", tag = "network")
    return networkApiCheckRequest(
        baseUrl = apiUrl,
        token = token,
        expectedDeviceId = key,
        expectedKeyId = keyId,
    )
}

internal fun MainViewModel.manualCheckNetworkTargetsImpl() {
    autoCheckNetworkTargetsImpl(manual = true)
}

internal fun MainViewModel.autoCheckNetworkTargetsImpl(manual: Boolean = false) {
    if (_networkAutoChecking.value) return
    // The management AP is intentionally offline during a remote capture.
    // Do not turn that expected outage into a failed API check.
    if (_remoteCaptureOperation.value.isInProgress) return
    val targets = _networkProfiles.value.entries
        .sortedByDescending { it.value.lastSuccessAtMs }
        .map { it.key to it.value }
    if (targets.isEmpty()) {
        _networkApiCheck.value = NetworkApiCheckResult()
        return
    }
    _networkAutoChecking.value = true
    if (manual) _networkManualChecking.value = true
    scope.launch {
        try {
            val results = coroutineScope {
                targets.map { (deviceId, profile) ->
                    async(Dispatchers.IO) {
                        deviceId to checkNetworkTarget(deviceId, profile)
                    }
                }.awaitAll()
            }
            val now = System.currentTimeMillis()
            var ready: Pair<String, NetworkApiCheckResult>? = null
            var detected: Pair<String, NetworkApiCheckResult>? = null
            var failure: Pair<String, NetworkApiCheckResult>? = null
            for ((deviceId, result) in results) {
                val current = _networkProfiles.value[deviceId] ?: continue
                val updated = current.copy(
                    lastCheckAtMs = now,
                    lastSuccessAtMs = if (result.kind == NetworkApiCheckKind.READY) {
                        now
                    } else {
                        current.lastSuccessAtMs
                    },
                )
                _networkProfiles.update { it + (deviceId to updated) }
                networkSettingsStore.save(deviceId, updated)
                if (result.kind == NetworkApiCheckKind.READY && ready == null) {
                    ready = deviceId to result
                } else if (result.nrsuiteApiDetected && detected == null) {
                    detected = deviceId to result
                } else if (failure == null) {
                    failure = deviceId to result
                }
            }
            val chosen = ready ?: detected ?: failure
            if (chosen != null) {
                // Automatic API checks must not switch the active device/profile.
                // Doing so rewrites the Remote Config form fields while the user
                // is editing SSID/password/API URL. Only use the check result for
                // the already-selected device; select a device only if none exists.
                val activeId = _activeNetworkDeviceId.value
                if (activeId.isNullOrBlank()) {
                    _activeNetworkDeviceId.value = chosen.first
                    _networkModeProfile.value = _networkProfiles.value[chosen.first]
                        ?: _networkModeProfile.value
                    networkSettingsStore.setSelectedDeviceId(chosen.first)
                }
                var selectedResult = results.firstOrNull { it.first == activeId }?.second
                    ?: chosen.second
                val authMismatch = selectedResult.kind == NetworkApiCheckKind.UNAUTHORIZED ||
                    selectedResult.kind == NetworkApiCheckKind.KEY_MISMATCH ||
                    selectedResult.kind == NetworkApiCheckKind.DEVICE_MISMATCH
                if (authMismatch) {
                    val repairTarget = selectedResult.deviceId
                        .ifBlank { activeId.orEmpty() }
                        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
                    val profile = _networkProfiles.value[repairTarget.uppercase()]
                        ?: _networkModeProfile.value
                    val repaired = repairRemoteApiCredentialIfNeeded(repairTarget, profile)
                    if (repaired != null) selectedResult = repaired
                }
                _networkApiCheck.value = selectedResult
                if (selectedResult.kind == NetworkApiCheckKind.READY) {
                    _networkLastSuccessAtMs.value = now
                    appendLog("Remote API verified for ${selectedResult.deviceId}.", tag = "network")
                }
            }
        } finally {
            _networkAutoChecking.value = false
            if (manual) _networkManualChecking.value = false
        }
    }
}

private suspend fun MainViewModel.checkNetworkTarget(
    deviceId: String,
    profile: NetworkProfile,
): NetworkApiCheckResult {
    val key = deviceId.uppercase()
    val credential = networkApiCredentialStore.load(key)
    val baseUrl = profile.apiUrl.ifBlank { credential?.apiUrl.orEmpty() }.trim().trimEnd('/')
    if (baseUrl.isBlank()) {
        return NetworkApiCheckResult(
            kind = NetworkApiCheckKind.ERROR,
            detail = "No API URL stored for $key. Connect over USB to configure it.",
        )
    }
    if (credential == null) {
        val identity = networkApiIdentityRequest(baseUrl, NETWORK_API_FAST_TIMEOUT_MS)
        return if (identity != null) {
            NetworkApiCheckResult(
                kind = NetworkApiCheckKind.ERROR,
                detail = "NRSuite API detected at $baseUrl, but no stored key is available. " +
                    "Connect the device over USB to pair it.",
                deviceId = identity.first,
                apiVersion = identity.second,
                nrsuiteApiDetected = true,
            )
        } else {
            NetworkApiCheckResult(
                kind = NetworkApiCheckKind.UNREACHABLE,
                detail = "No NRSuite API response from $baseUrl.",
            )
        }
    }
    val result = networkApiCheckRequest(
        baseUrl = baseUrl,
        token = credential.token,
        expectedDeviceId = credential.deviceId,
        expectedKeyId = credential.keyId,
        timeoutMs = NETWORK_API_FAST_TIMEOUT_MS,
    )
    if (result.kind == NetworkApiCheckKind.UNAUTHORIZED) {
        val identity = networkApiIdentityRequest(baseUrl, NETWORK_API_FAST_TIMEOUT_MS)
        if (identity != null) {
            return result.copy(
                detail = "NRSuite API detected, but the stored API key was rejected. " +
                    "Connect over USB and use Change key.",
                deviceId = identity.first,
                apiVersion = identity.second,
                nrsuiteApiDetected = true,
            )
        }
    }
    return result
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
    ensureNetworkProfileForDeviceImpl(deviceId, NetworkModeSelection.ACCESS_POINT)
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
        refreshNetworkApiKeyPresenceImpl()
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
            refreshNetworkApiKeyPresenceImpl()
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
    val apiBase = normalizeNetworkApiBaseUrl(profile.apiUrl.ifBlank { credential.apiUrl })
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
        val now = System.currentTimeMillis()
        val updated = _networkModeProfile.value.copy(
            lastCheckAtMs = now,
            lastSuccessAtMs = if (result.kind == NetworkApiCheckKind.READY) {
                now
            } else {
                _networkModeProfile.value.lastSuccessAtMs
            },
        )
        saveNetworkProfileImpl(updated)
        if (result.kind == NetworkApiCheckKind.READY) {
            _networkLastSuccessAtMs.value = now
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

private suspend fun MainViewModel.networkApiCheckRequest(
    baseUrl: String,
    token: String,
    expectedDeviceId: String,
    expectedKeyId: String,
    timeoutMs: Int = NETWORK_API_TIMEOUT_MS,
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
        connection = (openRemoteApiConnection(url) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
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
        ).copy(
            uptimeMs = json.optLong("uptime", 0L),
            heapBytes = json.optInt("heap", 0),
            heapMinFreeBytes = json.optInt("heap_min_free", 0),
            heapMaxAllocBytes = json.optInt("heap_max_alloc", 0),
            features = buildSet {
                json.optJSONArray("features")?.let { array ->
                    for (index in 0 until array.length()) {
                        val feature = array.optString(index, "").trim()
                        if (feature.isNotBlank()) add(feature)
                    }
                }
            },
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

private suspend fun networkApiIdentityRequest(
    baseUrl: String,
    timeoutMs: Int,
): Pair<String, Int>? = withContext(Dispatchers.IO) {
    val identityUrl = networkApiIdentityUrl(baseUrl) ?: return@withContext null
    val url = runCatching { URL(identityUrl) }.getOrNull() ?: return@withContext null
    var connection: HttpURLConnection? = null
    try {
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode !in 200..299) return@withContext null
        val body = connection.inputStream.bufferedReader().use { it.readText().take(4096) }
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        if (!json.optBoolean("ok", false)) return@withContext null
        if (json.optString("api") != "nrsuite") return@withContext null
        val deviceId = json.optString("device_id", "")
        val apiVersion = json.optInt("api_version", 0)
        if (deviceId.isBlank()) null else deviceId to apiVersion
    } catch (_: Throwable) {
        null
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

private suspend fun networkApiRebootRequest(
    baseUrl: String,
    token: String,
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val rebootUrl = networkApiRebootUrl(baseUrl)
        ?: return@withContext false to "Invalid API URL."
    val url = runCatching { URL(rebootUrl) }.getOrNull()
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
        val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
        if (code in 200..299) {
            true to "accepted"
        } else {
            false to "HTTP $code ${body.take(160)}".trim()
        }
    } catch (error: Throwable) {
        false to (error.message ?: error.javaClass.simpleName)
    } finally {
        connection?.disconnect()
    }
}


internal fun MainViewModel.refreshNetworkApiKeyPresenceImpl() {
    val deviceId = _networkModeProfile.value.expectedDeviceId
        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
        .trim()
    _networkApiKeyPresent.value = deviceId.isNotBlank() &&
        runCatching { networkApiCredentialStore.load(deviceId) != null }.getOrDefault(false)
}

/**
 * Refreshes whether the phone currently has a Wi-Fi transport and whether its
 * IPv4 /24 matches the configured management-AP endpoint. No SSID access is
 * required (and no location permission is requested).
 */
internal fun MainViewModel.refreshRemoteManagementApConnectivityImpl() {
    val previous = _remoteManagementApConnectivity.value
    val snapshot = runCatching {
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        if (connectivity == null) {
            RemoteManagementApConnectivity(
                wifiConnected = false,
                onExpectedManagementNetwork = null,
                updatedAtMs = System.currentTimeMillis(),
            )
        } else {
            val active = connectivity.activeNetwork
            val activeCaps = active?.let { connectivity.getNetworkCapabilities(it) }
            val wifiNetwork = active?.takeIf {
                activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: connectivity.allNetworks.firstOrNull { network ->
                connectivity.getNetworkCapabilities(network)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            if (wifiNetwork == null) {
                RemoteManagementApConnectivity(
                    wifiConnected = false,
                    onExpectedManagementNetwork = null,
                    updatedAtMs = System.currentTimeMillis(),
                )
            } else {
                val linkProperties = connectivity.getLinkProperties(wifiNetwork)
                val localIpv4 = linkProperties?.linkAddresses
                    ?.mapNotNull { link ->
                        (link.address as? java.net.Inet4Address)?.hostAddress
                    }
                    ?.firstOrNull { !it.startsWith("127.") }
                    .orEmpty()
                val expectedPrefix = managementSubnetPrefix(
                    _networkModeProfile.value.apiUrl,
                )
                val actualPrefix = ipv4Slash24Prefix(localIpv4)
                val expectedMatch = if (expectedPrefix != null && actualPrefix != null) {
                    expectedPrefix == actualPrefix
                } else {
                    null
                }
                RemoteManagementApConnectivity(
                    wifiConnected = true,
                    onExpectedManagementNetwork = expectedMatch,
                    localIpv4 = localIpv4,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }
    }.getOrElse {
        RemoteManagementApConnectivity(updatedAtMs = System.currentTimeMillis())
    }
    _remoteManagementApConnectivity.value = snapshot
    // A Wi-Fi transition from disconnected to connected is the earliest
    // reliable hint that the management AP is back. Fetch the result now
    // instead of waiting for the next polling backoff interval.
    if (snapshot.wifiConnected == true &&
        previous.wifiConnected != true &&
        _remoteCaptureOperation.value.phase ==
        com.swp81x.nrsuite.core.network.RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP
    ) {
        refreshRemoteHandshakeCaptureImpl()
    }
}
